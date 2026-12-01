"""Own conversion of an OFFICIAL AI4Bharat IndicConformer .nemo -> sherpa-onnx NeMo TRANSDUCER (one language), so hotwords
(names, slang) can bias decoding. Weights via torch.load(weights_only=True); modules rebuilt from mainline NeMo / plain torch.
usage: export_rnnt.py <official.nemo> <lang> <out_dir>"""
import sys, os, tarfile, torch, onnx
from omegaconf import OmegaConf
from onnxruntime.quantization import QuantType, quantize_dynamic
from nemo.collections.asr.modules import ConformerEncoder
src, lang, out = sys.argv[1:4]
raw = f'{out}/raw'; os.makedirs(raw, exist_ok=True)
with tarfile.open(src) as t:
    t.extract('./model_config.yaml', raw, filter='data'); t.extract('./model_weights.ckpt', raw, filter='data')
    cfg0 = OmegaConf.load(f'{raw}/model_config.yaml')
    vocab_file = str(cfg0.tokenizer.langs[lang].spe_tokenizer_vocab).replace('nemo:', '')
    t.extract('./' + vocab_file, raw, filter='data')
cfg = cfg0
langs = list(cfg.joint.language_keys); li = langs.index(lang); V = 256
ec = OmegaConf.to_container(cfg.encoder); ec.pop('_target_')
enc = ConformerEncoder(**ec).eval()
sd = torch.load(f'{raw}/model_weights.ckpt', map_location='cpu', weights_only=True)
enc.load_state_dict({k[8:]: v for k, v in sd.items() if k.startswith('encoder.')}, strict=True)
E = sd['decoder.prediction.embed.weight']; assert E.shape[0] == len(langs) * V + 1
H = E.shape[1]
emb = torch.nn.Embedding(V + 1, H); emb.weight.data = torch.cat([E[:V], E[-1:]]).clone()  # prediction net uses LOCAL ids 0..255 for every language + the shared blank (verified 11-30)
lstm = torch.nn.LSTM(H, H, 1)
lstm.load_state_dict({k.split('lstm.')[1]: v for k, v in sd.items() if k.startswith('decoder.prediction.dec_rnn.lstm.')})
jenc = torch.nn.Linear(512, 640); jenc.load_state_dict({'weight': sd['joint.enc.weight'], 'bias': sd['joint.enc.bias']})
jpred = torch.nn.Linear(H, 640); jpred.load_state_dict({'weight': sd['joint.pred.weight'], 'bias': sd['joint.pred.bias']})
jout = torch.nn.Linear(640, V + 1); jout.load_state_dict({'weight': sd[f'joint.joint_net.2.{lang}.weight'], 'bias': sd[f'joint.joint_net.2.{lang}.bias']})
class Enc(torch.nn.Module):
    def __init__(s): super().__init__(); s.e = enc
    def forward(s, audio_signal, length): return s.e(audio_signal=audio_signal, length=length)
class Dec(torch.nn.Module):
    def __init__(s): super().__init__(); s.emb, s.lstm = emb, lstm
    def forward(s, targets, target_length, h, c):
        y = s.emb(targets.long()).transpose(0, 1)          # [U, N, H]
        g, (h2, c2) = s.lstm(y, (h, c))
        return g.permute(1, 2, 0), target_length, h2, c2   # [N, H, U]
class Join(torch.nn.Module):
    def __init__(s): super().__init__(); s.a, s.b, s.o = jenc, jpred, jout
    def forward(s, encoder_outputs, decoder_outputs):
        f = s.a(encoder_outputs.transpose(1, 2)).unsqueeze(2)  # [N, T, 1, 640]
        g = s.b(decoder_outputs.transpose(1, 2)).unsqueeze(1)  # [N, 1, U, 640]
        return s.o(torch.relu(f + g)).log_softmax(-1)          # [N, T, U, V+1]
enc.update_max_seq_length(seq_length=ec.get('pos_emb_max_len', 5000), device=torch.device('cpu'))
kw = dict(opset_version=17, dynamo=False)
with torch.no_grad():
    torch.onnx.export(Enc().eval(), (torch.randn(1, 80, 400), torch.tensor([400])), f'{out}/encoder.onnx', input_names=['audio_signal', 'length'],
                      output_names=['outputs', 'encoded_lengths'], dynamic_axes={'audio_signal': {0: 'N', 2: 'T'}, 'length': {0: 'N'}, 'outputs': {0: 'N', 2: 'T2'}, 'encoded_lengths': {0: 'N'}}, **kw)
    torch.onnx.export(Dec().eval(), (torch.zeros(1, 1, dtype=torch.int32), torch.ones(1, dtype=torch.int32), torch.zeros(1, 1, H), torch.zeros(1, 1, H)), f'{out}/decoder.onnx',
                      input_names=['targets', 'target_length', 'states.1', 'states.2'], output_names=['outputs', 'prednet_lengths', 'states', 'states_c'],
                      dynamic_axes={'targets': {0: 'N', 1: 'U'}, 'target_length': {0: 'N'}, 'states.1': {1: 'N'}, 'states.2': {1: 'N'}, 'outputs': {0: 'N', 2: 'U'}, 'prednet_lengths': {0: 'N'}, 'states': {1: 'N'}, 'states_c': {1: 'N'}}, **kw)
    torch.onnx.export(Join().eval(), (torch.randn(1, 512, 10), torch.randn(1, H, 1)), f'{out}/joiner.onnx', input_names=['encoder_outputs', 'decoder_outputs'], output_names=['outputs'],
                      dynamic_axes={'encoder_outputs': {0: 'N', 2: 'T'}, 'decoder_outputs': {0: 'N', 2: 'U'}, 'outputs': {0: 'N', 1: 'T', 2: 'U'}}, **kw)
m = onnx.load(f'{out}/encoder.onnx')
meta = {'vocab_size': str(V), 'normalize_type': str(cfg.preprocessor.normalize), 'pred_rnn_layers': '1', 'pred_hidden': str(H),
        'subsampling_factor': str(ec['subsampling_factor']), 'model_type': 'EncDecHybridRNNTCTCBPEModel', 'version': '1', 'model_author': 'ai4bharat', 'language': lang,
        'comment': f'Converted locally from the official AI4Bharat .nemo ({os.path.basename(src)}); transducer branch, {lang} head only'}
for k, v in meta.items(): p = m.metadata_props.add(); p.key, p.value = k, v
onnx.save(m, f'{out}/encoder.onnx')
for n in ('encoder', 'decoder', 'joiner'):
    quantize_dynamic(model_input=f'{out}/{n}.onnx', model_output=f'{out}/{n}.int8.onnx', weight_type=QuantType.QUInt8); os.remove(f'{out}/{n}.onnx')
vocab = list(cfg.aux_ctc.decoder.vocabulary)[li * V:(li + 1) * V]
with open(f'{out}/tokens.txt', 'w', encoding='utf-8') as f:
    for i, s in enumerate(vocab): f.write(f'{s} {i}\n')
    f.write(f'<blk> {V}\n')
os.replace(f'{raw}/{vocab_file}', f'{out}/bpe.vocab')
for n in os.listdir(raw): os.remove(f'{raw}/{n}')
os.rmdir(raw); print('ok', lang, meta['comment'])

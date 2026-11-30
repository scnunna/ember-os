"""Own conversion of an OFFICIAL AI4Bharat IndicConformer .nemo -> sherpa-onnx CTC (one language).
No pickled code is executed: weights are read with torch.load(weights_only=True); the network is rebuilt from mainline
NeMo's ConformerEncoder using the YAML config, and only the chosen language's 256 rows (+ blank) of the multi-softmax
CTC head are kept.   usage: export_indic.py <official.nemo> <lang> <out_dir>"""
import sys, os, tarfile, torch, onnx
from omegaconf import OmegaConf
from onnxruntime.quantization import QuantType, quantize_dynamic
from nemo.collections.asr.modules import ConformerEncoder
src, lang, out = sys.argv[1:4]; raw = f'{out}/raw'; os.makedirs(raw, exist_ok=True)
with tarfile.open(src) as t:
    for n in ('./model_config.yaml', './model_weights.ckpt'): t.extract(n, raw, filter='data')
cfg = OmegaConf.load(f'{raw}/model_config.yaml')
langs = list(cfg.joint.language_keys); li = langs.index(lang); V = 256
ec = OmegaConf.to_container(cfg.encoder); ec.pop('_target_')
enc = ConformerEncoder(**ec).eval()
sd = torch.load(f'{raw}/model_weights.ckpt', map_location='cpu', weights_only=True)
enc.load_state_dict({k[len('encoder.'):]: v for k, v in sd.items() if k.startswith('encoder.')}, strict=True)
W, b = sd['ctc_decoder.decoder_layers.0.weight'], sd['ctc_decoder.decoder_layers.0.bias']
assert W.shape[0] == len(langs) * V + 1, W.shape
rows = list(range(li * V, (li + 1) * V)) + [W.shape[0] - 1]
head = torch.nn.Conv1d(W.shape[1], V + 1, 1); head.weight.data, head.bias.data = W[rows].clone(), b[rows].clone()
vocab = list(cfg.aux_ctc.decoder.vocabulary)[li * V:(li + 1) * V]
with open(f'{out}/tokens.txt', 'w', encoding='utf-8') as f:
    for i, s in enumerate(vocab): f.write(f'{s} {i}\n')
    f.write(f'<blk> {V}\n')
class Ctc(torch.nn.Module):
    def __init__(s): super().__init__(); s.enc, s.head = enc, head
    def forward(s, audio_signal, length):
        e, _ = s.enc(audio_signal=audio_signal, length=length)
        return s.head(e).transpose(1, 2).log_softmax(-1)
m = Ctc().eval(); enc.update_max_seq_length(seq_length=ec.get('pos_emb_max_len', 5000), device=torch.device('cpu'))
x, l = torch.randn(1, 80, 400), torch.tensor([400], dtype=torch.int64)
fp = f'{out}/model.onnx'
with torch.no_grad():
    torch.onnx.export(m, (x, l), fp, input_names=['audio_signal', 'length'], output_names=['logprobs'], opset_version=17, dynamo=False,
                      dynamic_axes={'audio_signal': {0: 'N', 2: 'T'}, 'length': {0: 'N'}, 'logprobs': {0: 'N', 1: 'T2'}})
mo = onnx.load(fp)
meta = {'vocab_size': str(V + 1), 'normalize_type': str(cfg.preprocessor.normalize), 'subsampling_factor': str(ec['subsampling_factor']),
        'model_type': 'EncDecCTCModelBPE', 'version': '1', 'model_author': 'ai4bharat', 'language': lang,
        'comment': f'Converted locally from the official AI4Bharat .nemo ({os.path.basename(src)}); CTC head, {lang} rows only'}
for k, v in meta.items(): p = mo.metadata_props.add(); p.key, p.value = k, v
onnx.save(mo, fp)
quantize_dynamic(model_input=fp, model_output=f'{out}/model.int8.onnx', weight_type=QuantType.QUInt8)
os.remove(fp); [os.remove(f'{raw}/{n}') for n in os.listdir(raw)]; os.rmdir(raw)
print('ok', lang, 'index', li, meta['comment'])

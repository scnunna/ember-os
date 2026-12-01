import sys, csv, soundfile as sf, sherpa_onnx, jiwer, re, unicodedata
sys.stdout.reconfigure(encoding='utf-8')
d = 'rnnt/te'
def mk(**kw): return sherpa_onnx.OfflineRecognizer.from_transducer(encoder=f'{d}/encoder.int8.onnx', decoder=f'{d}/decoder.int8.onnx', joiner=f'{d}/joiner.int8.onnx', tokens=f'{d}/tokens.txt', num_threads=4, model_type='nemo_transducer', **kw)
recs = {'greedy': mk(), 'beam': mk(decoding_method='modified_beam_search'), 'beam+hot': mk(decoding_method='modified_beam_search', hotwords_file='rnnt/hot_te.txt', hotwords_score=2.0, modeling_unit='bpe', bpe_vocab=f'{d}/bpe.vocab')}
rows = list(csv.reader(open('dl/fleurs/dev.tsv', encoding='utf-8'), delimiter='\t', quoting=csv.QUOTE_NONE))
x, sr = sf.read('dl/fleurs/dev/' + rows[0][1], dtype='float32')
for n, r in recs.items():
    s = r.create_stream(); s.accept_waveform(sr, x); r.decode_stream(s); print(n, '|', s.result.text)
# regression check: does the hotword list hurt other sentences?
norm = lambda t: re.sub(r'\s+', ' ', ''.join(c if not unicodedata.category(c).startswith('P') else ' ' for c in unicodedata.normalize('NFC', t.lower()))).strip()
for n in ('beam', 'beam+hot'):
    seen, R, H = set(), [], []
    for row in rows:
        if row[0] in seen: continue
        seen.add(row[0]); x, sr = sf.read('dl/fleurs/dev/' + row[1], dtype='float32')
        s = recs[n].create_stream(); s.accept_waveform(sr, x); recs[n].decode_stream(s); R.append(norm(row[2])); H.append(norm(s.result.text))
        if len(seen) >= 60: break
    print(n, 'WER on 60 sentences', round(jiwer.wer(R, H) * 100, 1))

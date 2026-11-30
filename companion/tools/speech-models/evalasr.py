"""Score one sherpa-onnx engine on FLEURS clips: python evalasr.py <engine> <lang_dir> <whisper_lang> <n> <model args...>"""
import sys, csv, re, time, unicodedata, soundfile as sf, numpy as np, sherpa_onnx, jiwer
sys.stdout.reconfigure(encoding="utf-8")
eng, d, wl, n = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4]); a = sys.argv[5:]
if eng == 'ctc': rec = sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=a[0], tokens=a[1], num_threads=4)
elif eng == 'rnnt': rec = sherpa_onnx.OfflineRecognizer.from_transducer(encoder=a[0], decoder=a[1], joiner=a[2], tokens=a[3], num_threads=4, model_type='nemo_transducer')
else: rec = sherpa_onnx.OfflineRecognizer.from_whisper(encoder=a[0], decoder=a[1], tokens=a[2], language=wl, task='transcribe', num_threads=4)
def norm(t):
    t = unicodedata.normalize('NFC', t.lower())
    t = ''.join(c if not unicodedata.category(c).startswith('P') else ' ' for c in t)
    return re.sub(r'\s+', ' ', t).strip()
rows = list(csv.reader(open(f'{d}/dev.tsv', encoding='utf-8'), delimiter='\t', quoting=csv.QUOTE_NONE))
seen, refs, hyps, audio_s, t0 = set(), [], [], 0.0, time.time()
for r in rows:
    if r[0] in seen: continue  # one speaker per sentence
    seen.add(r[0])
    x, sr = sf.read(f'{d}/dev/{r[1]}', dtype='float32')
    s = rec.create_stream(); s.accept_waveform(sr, x); rec.decode_stream(s)
    refs.append(norm(r[2])); hyps.append(norm(s.result.text)); audio_s += len(x) / sr
    if len(refs) >= n: break
el = time.time() - t0
print(f'{eng} {d.split("/")[-1]} n={len(refs)} WER={jiwer.wer(refs,hyps)*100:.1f}% CER={jiwer.cer(refs,hyps)*100:.1f}% speed={audio_s/el:.1f}x realtime')
for i in range(3): print('  REF:', refs[i]); print('  HYP:', hyps[i])

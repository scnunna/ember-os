"""Mixed-language picker test: Whisper LID for en/fr/es, else the most confident IndicConformer."""
import sys, csv, re, collections, statistics as st, soundfile as sf, sherpa_onnx
sys.stdout.reconfigure(encoding='utf-8')
W = 'dl/wb/sherpa-onnx-whisper-base'
lid = sherpa_onnx.SpokenLanguageIdentification(sherpa_onnx.SpokenLanguageIdentificationConfig(
    whisper=sherpa_onnx.SpokenLanguageIdentificationWhisperConfig(encoder=f'{W}/base-encoder.int8.onnx', decoder=f'{W}/base-decoder.int8.onnx'), num_threads=4))
ind = {l: sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=f'conv2/{l}/model.int8.onnx', tokens=f'conv2/{l}/tokens.txt', num_threads=4) for l in ['te','hi','pa','gu']}
EU = {'en','fr','es'}
def conf(rec, x, sr):
    s = rec.create_stream(); s.accept_waveform(sr, x); rec.decode_stream(s)
    m = re.match(r'\s*<c(\d+)>', s.result.text); return int(m.group(1)) if m else 0
sets = {'all7': ['te','hi','pa','gu','en','fr','es'], 'te+hi+en': ['te','hi','en'], 'pa+hi+en': ['pa','hi','en'], 'gu+hi+en': ['gu','hi','en']}
N = int(sys.argv[1])
res = collections.defaultdict(collections.Counter); confs = collections.defaultdict(list)
for d, want in [('fleurs','te'),('fleurs_hi_in','hi'),('fleurs_pa_in','pa'),('fleurs_gu_in','gu'),('fleurs_en_us','en'),('fleurs_fr_fr','fr'),('fleurs_es_419','es')]:
    rows = list(csv.reader(open(f'dl/{d}/dev.tsv', encoding='utf-8'), delimiter='\t', quoting=csv.QUOTE_NONE)); seen = set()
    for r in rows:
        if r[0] in seen: continue
        seen.add(r[0])
        x0, sr = sf.read(f'dl/{d}/dev/{r[1]}', dtype='float32')
        for secs in (4, 30):
            x = x0[: sr * secs]
            s = lid.create_stream(); s.accept_waveform(sr, x); wl = lid.compute(s)
            c = {l: conf(rec, x, sr) for l, rec in ind.items()}
            if secs == 30: confs[want].append(c)
            for name, cand in sets.items():
                if want not in cand: continue
                if wl in EU and wl in cand: got = wl
                else:
                    ic = {l: v for l, v in c.items() if l in cand}
                    got = max(ic, key=ic.get) if ic else wl
                res[(name, secs)][got == want] += 1
        if len(seen) >= N: break
for k in sorted(res): print(k, f'{res[k][True]}/{res[k][True]+res[k][False]} correct')
for l, cs in confs.items(): print(l, {m: round(st.mean(c[m] for c in cs)) for m in ['te','hi','pa','gu']})

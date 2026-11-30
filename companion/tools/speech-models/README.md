# Phone speech models (laptop test 2026-11-30)

Goal: offline speech-to-text on the Pixel for Telugu, Punjabi, Hindi, Gujarati, French, Spanish (POC).
Test: 100 FLEURS **dev** sentences per language (real speakers, one recording per sentence), sherpa-onnx 2.0.3 CPU, 4 threads.
WER = words wrong, CER = letters wrong (punctuation removed, lower-case).

| Language | Model | Size | WER | CER | Whisper base WER (today on phone) |
|---|---|---|---|---|---|
| Telugu   | IndicConformer te (own conversion) | 131 MB | 23.9% | 6.8% | 117.8% |
| Hindi    | IndicConformer hi (own conversion) | 131 MB | 13.4% | 5.6% | 103.8% |
| Punjabi  | IndicConformer pa (own conversion) | 131 MB | 17.8% | 6.3% | 109.1% |
| Gujarati | IndicConformer gu (own conversion) | 131 MB | 17.6% | 4.7% | 108.8% |
| French   | NeMo FastConformer transducer en-de-es-fr int8 (k2-fsa release) | 101 MB | 10.1% | 5.3% | 33.1% |
| Spanish  | same model | (shared) | 7.3% | 2.9% | 13.7% |

Telugu errors are mostly English words written in Telugu script (FLEURS keeps them in Latin letters).

## Own conversion (owner rule: no third-party converted files)
`export_indic.py <official.nemo> <lang> <out>` reads the OFFICIAL AI4Bharat checkpoint
(objectstore.e2enetworks.net/indicconformer/models/indicconformer_stt_<lang>_hybrid_rnnt_large.nemo, MIT) with
`torch.load(weights_only=True)` (no pickled code runs), rebuilds mainline NeMo 3.0 `ConformerEncoder` from the YAML, keeps the
language's 256 rows + blank of the multi-softmax CTC head, exports ONNX opset 17, int8 dynamic quantization.
Check: our Telugu conversion scores 23.9% vs 23.8% for the community file csndhanasekar/sherpa-onnx-indicconformer-te-int8
(same tokens) - so the community file is not needed. Android config: OfflineNemoEncDecCtcModelConfig.

Converted files live on the laptop in %LOCALAPPDATA%\nunna\models (not in git).

| File | sha256 |
|---|---|
| official te.nemo | 70aea39388043beae2b06af21df47811d23a743ac5641d7b5c0d20d04fa87a3c |
| official hi.nemo | 7cad1308751a56aed1fda1f30c9078077b1906a2e04454f92128d327561d9008 |
| official pa.nemo | 5283fd53768d9791058c7d548aba3a32ac7cab663488d2d159757fe9d437b7b6 |
| official gu.nemo | 432e804554724060242811633f4f861c81c2b55fafe804d0eba0d89e022cec88 |
| indicconformer-te-int8/model.int8.onnx | e08cb7d3e0d904ff85d5013db77110d9c3f129e28628882019dd9de9228b787c |
| indicconformer-te-int8/tokens.txt | 02488cdcc1e893b392b1ba24f47508e7b7c64b117be249a0d09c5d8b65ecdfcb |
| indicconformer-hi-int8/model.int8.onnx | 74eb1529a9b2a90e4a444bf35c1b97e1090562a452eef33649e2f36b297bc03f |
| indicconformer-hi-int8/tokens.txt | 9c96bfa9a553e336ebcaca1ea3427d4921e02e502f4ef22a8c864cdba2830cc4 |
| indicconformer-pa-int8/model.int8.onnx | 664fbd7b85053e5b0be85191792ff9f3bdfb9957bda267392837c9305019c74a |
| indicconformer-pa-int8/tokens.txt | dc28d754db787dae9087e55cfec946229ef99ac02200cab0d430b3e4bcc82702 |
| indicconformer-gu-int8/model.int8.onnx | 37ad106b547448dee91db81e5b38d47fcab386fe41f924d1654ffd0ec0c34e95 |
| indicconformer-gu-int8/tokens.txt | 8ebf005ecf976e73766cbdfb736802307806c3df6fb7fab723fddb924550747b |
| sherpa-onnx-nemo-fast-conformer-transducer-en-de-es-fr-14288-int8.tar.bz2 (GitHub k2-fsa asr-models) | 69416bd0845a8c1e78a110e7a6434fcf94af0c0c905d4d4d288e42d7b013af74 |

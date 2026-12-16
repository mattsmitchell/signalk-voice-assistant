set -euo pipefail
git clone --depth 1 --branch v1.7.6 https://github.com/ggml-org/whisper.cpp.git native/whisper
for model in base.en tiny.en; do
  curl -fL --retry 4 "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-$model.bin?download=true" -o "src/main/assets/$model.bin"
done
echo '137c40403d78fd54d454da0f9bd998f78703390c  src/main/assets/base.en.bin' | sha1sum -c -
echo 'c78c86eb1a8faa21b369bcd33207cc90d64ae9df  src/main/assets/tiny.en.bin' | sha1sum -c -

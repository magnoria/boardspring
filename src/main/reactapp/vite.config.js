import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { OCR_FILES } from './src/utils/ocrFiles.js'

// 사진 글자 추출(/ocr)에 필요한 파일을 우리 사이트에서 직접 내보낸다 (외부 CDN 을 쓰지 않으려고).
// 라이브러리가 파일 이름을 정해 두어서 해시를 붙일 수 없다 → 대신 폴더 이름에 버전을 넣는다
function ocrFiles() {
  const require = createRequire(import.meta.url)
  const sources = {
    'worker.min.js': 'tesseract.js/dist/worker.min.js',
    'core.wasm.js': 'tesseract.js-core/tesseract-core-simd-lstm.wasm.js',
    'kor.traineddata.gz': '@tesseract.js-data/kor/4.0.0_best_int/kor.traineddata.gz',
    'eng.traineddata.gz': '@tesseract.js-data/eng/4.0.0_best_int/eng.traineddata.gz',
  }
  const read = name => readFileSync(require.resolve(sources[name]))
  return {
    name: 'ocr-files',
    generateBundle() {
      for (const name of Object.keys(sources)) {
        this.emitFile({ type: 'asset', fileName: `${OCR_FILES.slice(1)}/${name}`, source: read(name) })
      }
    },
    configureServer(server) {
      server.middlewares.use(OCR_FILES, (request, response, next) => {
        const name = request.url.slice(1).split('?')[0]
        if (!Object.hasOwn(sources, name)) return next()
        response.setHeader('Content-Type', name.endsWith('.js') ? 'text/javascript' : 'application/octet-stream')
        response.end(read(name))
      })
    },
  }
}

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), ocrFiles()],
})

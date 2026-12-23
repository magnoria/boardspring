// 글자 인식 파일이 놓이는 주소. nginx 가 /assets/ 를 30일 캐시하므로
// tesseract.js 나 학습 데이터 버전을 올리면 이 폴더 이름도 꼭 바꾼다 (vite.config.js 가 같이 쓴다)
export const OCR_FILES = '/assets/ocr-7.0.0'

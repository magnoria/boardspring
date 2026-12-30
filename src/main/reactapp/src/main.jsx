import React from 'react'
import ReactDOM from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import App from '../src/App'
import { watchInstallPrompt } from './utils/appInstall'
import './styles.css'
import './glam.css'

// 브라우저의 설치 신호는 화면이 그려지기 전에 올 수도 있어 가장 먼저 듣기 시작한다
watchInstallPrompt()

ReactDOM.createRoot(document.getElementById('root')).render(
  <React.StrictMode>
    <BrowserRouter>
    <App />
    </BrowserRouter>
  </React.StrictMode>,
)

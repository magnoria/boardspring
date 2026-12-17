import { Route, Routes }  from "react-router-dom";
import Laout from './components/Layout';
import PostListPage from "../src/pages/PostListPage";
import SignupPage from "../src/pages/SignupPage";
import LoginPage from "../src/pages/LoginPage";
import PostCreatePage from "../src/pages/PostCreatePage";
import PostDetailPage from "../src/pages/PostDetailPage";
import PostEditPage from "../src/pages/PostEditPage";
import NoticePage from './pages/NoticePage'
import NoticeDetailPage from './pages/NoticeDetailPage'
import NoticeFormPage from './pages/NoticeFormPage'
import AdminUsersPage from './pages/AdminUsersPage'
import AdminFilesPage from './pages/AdminFilesPage';
import AdminActivityPage from './pages/AdminActivityPage';
import AboutPage from './pages/AboutPage'


function App(){
  return (
    <Laout>
      <Routes>
        <Route path="/" element={<PostListPage />} />
        <Route path="/signup" element={<SignupPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/posts/new" element={<PostCreatePage />} />
        <Route path="/posts/:id" element={<PostDetailPage />} />
        <Route path="/posts/:id/edit" element={<PostEditPage />} />
        <Route path="/notice" element={<NoticePage />} />
        <Route path="/notices/new" element={<NoticeFormPage />} />
        <Route path="/notices/:id" element={<NoticeDetailPage />} />
        <Route path="/notices/:id/edit" element={<NoticeFormPage />} />
        <Route path="/admin/users" element={<AdminUsersPage />} />
        <Route path="/admin/files" element={<AdminFilesPage />} />
        <Route path="/admin/activity" element={<AdminActivityPage />} />
        <Route path="/about" element={<AboutPage />} />
      </Routes>
    </Laout>
  )
}

export default App
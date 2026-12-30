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
import AdminStatusPage from './pages/AdminStatusPage';
import AboutPage from './pages/AboutPage'
import StudyNotesPage from './pages/StudyNotesPage'
import AdminNotifyPage from './pages/AdminNotifyPage'
import PasswordPage from './pages/PasswordPage'
import MyActivityPage from './pages/MyActivityPage'
import BookmarksPage from './pages/BookmarksPage'
import MemberNotesPage from './pages/MemberNotesPage'
import SharedNotesPage from './pages/SharedNotesPage'
import MeetupGate from './components/MeetupGate'
import MeetupsPage from './pages/MeetupsPage'
import MeetupFormPage from './pages/MeetupFormPage'
import MeetupDetailPage from './pages/MeetupDetailPage'
import OcrPage from './pages/OcrPage'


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
        <Route path="/admin/status" element={<AdminStatusPage />} />
        <Route path="/admin/notify" element={<AdminNotifyPage />} />
        <Route path="/admin/study-notes" element={<StudyNotesPage />} />
        <Route path="/me/activity" element={<MyActivityPage />} />
        <Route path="/me/password" element={<PasswordPage />} />
        <Route path="/me/bookmarks" element={<BookmarksPage />} />
        <Route path="/me/notes" element={<MemberNotesPage />} />
        <Route path="/shared-notes" element={<SharedNotesPage />} />
        <Route path="/shared-notes/:id" element={<SharedNotesPage />} />
        <Route element={<MeetupGate />}>
          <Route path="/meetups" element={<MeetupsPage />} />
          <Route path="/meetups/new" element={<MeetupFormPage key="new" />} />
          <Route path="/meetups/:id" element={<MeetupDetailPage />} />
          <Route path="/meetups/:id/edit" element={<MeetupFormPage key="edit" />} />
        </Route>
        <Route path="/ocr" element={<OcrPage />} />
        <Route path="/about" element={<AboutPage />} />
      </Routes>
    </Laout>
  )
}

export default App

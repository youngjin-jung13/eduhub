import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Route, Routes } from 'react-router-dom';
import AdminCoursesPage from './AdminCoursesPage';
import AppHeader from './AppHeader';
import CoursePage from './CoursePage';
import SessionRosterPage from './SessionRosterPage';
import './styles.css';

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <AppHeader />
      <Routes>
        <Route path="/" element={<CoursePage />} />
        <Route path="/admin/courses" element={<AdminCoursesPage />} />
        <Route path="/admin/sessions/:sessionId/roster" element={<SessionRosterPage />} />
      </Routes>
    </BrowserRouter>
  </StrictMode>,
);

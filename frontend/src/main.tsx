import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import CoursePage from './CoursePage';
import './styles.css';

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <CoursePage />
  </StrictMode>,
);

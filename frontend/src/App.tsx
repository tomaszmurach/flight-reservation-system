import { BrowserRouter, Link, Navigate, Route, Routes } from 'react-router'
import { EmptyState } from './components/Feedback'
import { Layout } from './components/Layout'
import { ToastProvider } from './components/toast/ToastProvider'
import { FlightsPage } from './features/flights/FlightsPage'
import { PassengersPage } from './features/passengers/PassengersPage'
import { ReservationsPage } from './features/reservations/ReservationsPage'

export function App() {
  return (
    <BrowserRouter>
      <ToastProvider>
        <Routes>
          <Route element={<Layout />}>
            <Route index element={<Navigate to="/flights" replace />} />
            <Route path="flights" element={<FlightsPage />} />
            <Route path="passengers" element={<PassengersPage />} />
            <Route path="reservations" element={<ReservationsPage />} />
            <Route
              path="*"
              element={
                <EmptyState title="Page not found">
                  <Link to="/flights" className="font-medium text-indigo-600 hover:text-indigo-500">
                    Go to flights
                  </Link>
                </EmptyState>
              }
            />
          </Route>
        </Routes>
      </ToastProvider>
    </BrowserRouter>
  )
}

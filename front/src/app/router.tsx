import { createBrowserRouter } from 'react-router-dom'
import { AuthPage } from '../pages/AuthPage'
import { HomePage } from '../pages/HomePage'
import { SimulationEntryPage } from '../pages/SimulationEntryPage'
import { TradingPage } from '../pages/TradingPage'
import { RequireAuth } from '../shared/auth/RequireAuth'

export const router = createBrowserRouter([
  {
    path: '/',
    element: <HomePage />,
  },
  {
    path: '/auth',
    element: <AuthPage />,
  },
  {
    path: '/simulation',
    element: (
      <RequireAuth>
        <SimulationEntryPage />
      </RequireAuth>
    ),
  },
  {
    path: '/trade/:simulationId',
    element: (
      <RequireAuth>
        <TradingPage />
      </RequireAuth>
    ),
  },
])

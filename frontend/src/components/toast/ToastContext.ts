import { createContext, useContext } from 'react'

export interface ToastApi {
  success: (message: string, title?: string) => void
  /** Shows an API error with its status, title and `detail`. */
  error: (error: unknown) => void
}

export const ToastContext = createContext<ToastApi | null>(null)

export function useToast(): ToastApi {
  const toast = useContext(ToastContext)
  if (toast === null) {
    throw new Error('useToast must be used inside <ToastProvider>')
  }
  return toast
}

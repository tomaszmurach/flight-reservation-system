import { useCallback, useState } from 'react'
import { passengersApi } from '../../api/passengers'
import type { Passenger } from '../../api/types'
import { Button } from '../../components/Button'
import { ConfirmDialog } from '../../components/ConfirmDialog'
import { ErrorAlert } from '../../components/ErrorAlert'
import { EmptyState, LoadingState, PageHeader, Panel } from '../../components/Feedback'
import { FilterInput } from '../../components/FilterInput'
import { tableCellClass, tableHeadClass } from '../../components/styles'
import { useToast } from '../../components/toast/ToastContext'
import { useApiData } from '../../hooks/useApiData'
import { useDebouncedValue } from '../../hooks/useDebouncedValue'
import { PassengerFormModal } from './PassengerFormModal'

type Dialog = { kind: 'create' } | { kind: 'edit'; passenger: Passenger } | { kind: 'delete'; passenger: Passenger }

const fullName = (passenger: Passenger) => `${passenger.firstName} ${passenger.lastName}`

export function PassengersPage() {
  const toast = useToast()
  const [search, setSearch] = useState('')
  const [dialog, setDialog] = useState<Dialog | null>(null)
  const [deleting, setDeleting] = useState(false)

  const debouncedSearch = useDebouncedValue(search)
  const loader = useCallback((signal: AbortSignal) => passengersApi.list(debouncedSearch, signal), [debouncedSearch])
  const { data: passengers, error, loading, reload } = useApiData(loader)

  const closeDialog = useCallback(() => setDialog(null), [])

  const onSaved = (passenger: Passenger, created: boolean) => {
    setDialog(null)
    toast.success(`${fullName(passenger)} has been ${created ? 'added' : 'updated'}.`)
    reload()
  }

  const confirmDelete = async (passenger: Passenger) => {
    if (deleting) {
      return
    }
    setDeleting(true)
    try {
      await passengersApi.remove(passenger.id)
      toast.success(`${fullName(passenger)} has been deleted.`)
    } catch (deleteError) {
      toast.error(deleteError)
    } finally {
      setDeleting(false)
      setDialog(null)
      reload()
    }
  }

  return (
    <>
      <PageHeader
        title="Passengers"
        description="Passengers who hold a reservation cannot be deleted until it is cancelled."
        action={<Button onClick={() => setDialog({ kind: 'create' })}>New passenger</Button>}
      />

      <Panel>
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 p-4">
          <FilterInput label="Search" value={search} onChange={setSearch} placeholder="Name or e-mail" />
        </div>

        {error !== undefined && (
          <div className="p-4">
            <ErrorAlert error={error} />
          </div>
        )}
        {loading && !passengers && <LoadingState />}
        {passengers && passengers.length === 0 && (
          <EmptyState title="No passengers found">
            {search.trim() !== '' ? 'Try a different search.' : 'Add the first passenger to get started.'}
          </EmptyState>
        )}
        {passengers && passengers.length > 0 && (
          <div className={`overflow-x-auto transition-opacity ${loading ? 'opacity-60' : ''}`}>
            <table className="min-w-full divide-y divide-slate-200">
              <thead className="bg-slate-50">
                <tr>
                  <th className={tableHeadClass}>Name</th>
                  <th className={tableHeadClass}>E-mail</th>
                  <th className={tableHeadClass}>Phone</th>
                  <th className={`${tableHeadClass} text-right`}>Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {passengers.map((passenger) => (
                  <tr key={passenger.id} className="hover:bg-slate-50">
                    <td className={`${tableCellClass} font-medium text-slate-900`}>{fullName(passenger)}</td>
                    <td className={tableCellClass}>{passenger.email}</td>
                    <td className={`${tableCellClass} whitespace-nowrap`}>{passenger.phoneNumber}</td>
                    <td className={`${tableCellClass} whitespace-nowrap text-right`}>
                      <div className="inline-flex gap-1.5">
                        <Button size="sm" variant="secondary" onClick={() => setDialog({ kind: 'edit', passenger })}>
                          Edit
                        </Button>
                        <Button
                          size="sm"
                          variant="secondary"
                          onClick={() => setDialog({ kind: 'delete', passenger })}
                        >
                          Delete
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Panel>

      {dialog?.kind === 'create' && (
        <PassengerFormModal onClose={closeDialog} onSaved={(passenger) => onSaved(passenger, true)} />
      )}
      {dialog?.kind === 'edit' && (
        <PassengerFormModal
          passenger={dialog.passenger}
          onClose={closeDialog}
          onSaved={(passenger) => onSaved(passenger, false)}
        />
      )}
      {dialog?.kind === 'delete' && (
        <ConfirmDialog
          title={`Delete ${fullName(dialog.passenger)}?`}
          confirmLabel="Delete passenger"
          busy={deleting}
          onConfirm={() => confirmDelete(dialog.passenger)}
          onCancel={closeDialog}
        >
          <p>
            {dialog.passenger.email} will be removed. This cannot be undone. A passenger who still holds a
            reservation cannot be deleted.
          </p>
        </ConfirmDialog>
      )}
    </>
  )
}

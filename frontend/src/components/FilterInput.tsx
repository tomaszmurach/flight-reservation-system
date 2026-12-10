import { inputClass } from './styles'

interface FilterInputProps {
  label: string
  value: string
  onChange: (value: string) => void
  placeholder: string
}

export function FilterInput({ label, value, onChange, placeholder }: FilterInputProps) {
  const id = `filter-${label.toLowerCase().replace(/\s+/g, '-')}`
  return (
    <div className="w-full sm:w-56">
      <label htmlFor={id} className="mb-1 block text-xs font-medium text-slate-600">
        {label}
      </label>
      <input
        id={id}
        type="search"
        className={inputClass(false)}
        value={value}
        placeholder={placeholder}
        onChange={(event) => onChange(event.target.value)}
      />
    </div>
  )
}

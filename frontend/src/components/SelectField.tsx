import type { SelectHTMLAttributes } from 'react'
import { HugeiconsIcon } from '@hugeicons/react'
import { ArrowDown01Icon } from '@hugeicons/core-free-icons'

export function SelectField({ children, className = '', ...props }: SelectHTMLAttributes<HTMLSelectElement>) {
  return (
    <div className="relative">
      <select
        {...props}
        className={`h-11 w-full appearance-none rounded-xl bg-current/8 pl-4 pr-10 text-sm outline-none focus-visible:outline-2 focus-visible:outline-[#3291FF] ${className}`}
      >
        {children}
      </select>
      <HugeiconsIcon
        icon={ArrowDown01Icon}
        className="pointer-events-none absolute right-3 top-1/2 size-4 -translate-y-1/2 opacity-55"
      />
    </div>
  )
}

import type { ComponentProps, MouseEvent } from 'react'
import { GlassDialogClose } from '@/components/liquid-glass/glass-dialog'

type SubmitEventLike = {
  preventDefault: () => void
  currentTarget: { form: { requestSubmit: () => void } | null }
}

export function submitClosestForm(event: SubmitEventLike) {
  event.preventDefault()
  event.currentTarget.form?.requestSubmit()
}

type Props = Omit<ComponentProps<typeof GlassDialogClose>, 'type' | 'onClick'>

export function SubmitDialogClose(props: Props) {
  return (
    <GlassDialogClose
      {...props}
      type="submit"
      onClick={(event: MouseEvent<HTMLButtonElement>) => submitClosestForm(event)}
    />
  )
}

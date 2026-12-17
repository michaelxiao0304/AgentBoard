import { HugeiconsIcon } from '@hugeicons/react'
import {
  GlassDialog,
  GlassDialogClose,
  GlassDialogContent,
  GlassDialogDescription,
  GlassDialogFooter,
  GlassDialogTitle,
  GlassDialogTrigger,
} from '@/components/liquid-glass/glass-dialog'
import { SubmitDialogClose } from '@/components/SubmitDialogClose'

export function PromptDialog({
  triggerIcon,
  triggerText,
  title,
  description,
  fieldLabel,
  fieldPlaceholder,
  value,
  onChange,
  submitText,
  onSubmit,
  multiline = false,
  destructive = false,
  disabled = false,
}: {
  triggerIcon: Parameters<typeof HugeiconsIcon>[0]['icon']
  triggerText: string
  title: string
  description: string
  fieldLabel: string
  fieldPlaceholder: string
  value: string
  onChange: (value: string) => void
  submitText: string
  onSubmit: () => void
  multiline?: boolean
  destructive?: boolean
  disabled?: boolean
}) {
  return (
    <GlassDialog>
      <GlassDialogTrigger size="sm" icon={<HugeiconsIcon icon={triggerIcon} />} iconPosition="start">
        {triggerText}
      </GlassDialogTrigger>
      <GlassDialogContent>
        <GlassDialogTitle>{title}</GlassDialogTitle>
        <GlassDialogDescription>{description}</GlassDialogDescription>
        <form
          method="dialog"
          className="flex flex-col gap-3"
          onSubmit={() => {
            onSubmit()
          }}
        >
          {multiline ? (
            <textarea
              aria-label={fieldLabel}
              placeholder={fieldPlaceholder}
              value={value}
              onChange={(event) => onChange(event.target.value)}
              required
              rows={3}
              className="rounded-xl bg-current/8 px-4 py-3 text-sm outline-none"
            />
          ) : (
            <input
              aria-label={fieldLabel}
              placeholder={fieldPlaceholder}
              value={value}
              onChange={(event) => onChange(event.target.value)}
              required
              className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none"
            />
          )}
          <GlassDialogFooter>
            <GlassDialogClose type="button">取消</GlassDialogClose>
            <SubmitDialogClose variant={destructive ? 'destructive' : 'solid'} disabled={disabled}>
              {submitText}
            </SubmitDialogClose>
          </GlassDialogFooter>
        </form>
      </GlassDialogContent>
    </GlassDialog>
  )
}

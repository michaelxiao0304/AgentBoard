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

export function ConfirmDialog({
  triggerIcon,
  triggerText,
  title,
  description,
  submitText,
  onSubmit,
  destructive = false,
  disabled = false,
}: {
  triggerIcon: Parameters<typeof HugeiconsIcon>[0]['icon']
  triggerText: string
  title: string
  description: string
  submitText: string
  onSubmit: () => void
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

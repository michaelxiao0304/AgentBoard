import { describe, expect, it, vi } from 'vitest'
import { submitClosestForm } from './SubmitDialogClose'

describe('submitClosestForm', () => {
  it('prevents the intercepted click and submits the enclosing form', () => {
    const requestSubmit = vi.fn()
    const preventDefault = vi.fn()
    submitClosestForm({
      preventDefault,
      currentTarget: { form: { requestSubmit } },
    })
    expect(preventDefault).toHaveBeenCalledOnce()
    expect(requestSubmit).toHaveBeenCalledOnce()
  })

  it('only prevents default when there is no enclosing form', () => {
    const preventDefault = vi.fn()
    submitClosestForm({
      preventDefault,
      currentTarget: { form: null },
    })
    expect(preventDefault).toHaveBeenCalledOnce()
  })
})

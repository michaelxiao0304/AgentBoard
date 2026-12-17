import { SelectField } from '@/components/SelectField'
import { CapabilityPicker } from '@/components/CapabilityPicker'
import { MessageContractField } from '@/components/MessageContractField'
import { TypeContractsField } from '@/components/TypeContractsField'

export const CLI_TYPES = ['CLAUDE_CODE', 'CODEX', 'ANTIGRAVITY', 'ZCODE', 'GEMINI', 'CURSOR', 'CATDESK', 'OTHER']

export interface AgentForm {
  name: string
  cliType: string
  description: string
  capabilities: string
  messageContract: string
  typeContracts: string
  systemPrompt: string
  workingDirectory: string
}

export function AgentFields({
  form,
  onChange,
  capabilityTags,
  onAddCapabilityTag,
  busy,
}: {
  form: AgentForm
  onChange: (key: keyof AgentForm, value: string) => void
  capabilityTags: string[]
  onAddCapabilityTag: (name: string) => Promise<string>
  busy?: boolean
}) {
  return (
    <>
      <input
        aria-label="智能体名称"
        placeholder="名称，如 Research PA"
        value={form.name}
        onChange={(e) => onChange('name', e.target.value)}
        required
        autoComplete="off"
        className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50 focus-visible:outline-2 focus-visible:outline-[#3291FF]"
      />
      <SelectField
        aria-label="CLI 类型"
        value={form.cliType}
        onChange={(e) => onChange('cliType', e.target.value)}
      >
        {CLI_TYPES.map((type) => (
          <option key={type} value={type}>{type}</option>
        ))}
      </SelectField>
      <input
        aria-label="能力描述"
        placeholder="能力描述"
        value={form.description}
        onChange={(e) => onChange('description', e.target.value)}
        className="h-11 rounded-xl bg-current/8 px-4 text-sm outline-none placeholder:opacity-50"
      />
      <CapabilityPicker
        value={form.capabilities}
        options={capabilityTags}
        disabled={busy}
        onChange={(value) => onChange('capabilities', value)}
        onAddOption={onAddCapabilityTag}
      />
      <MessageContractField
        value={form.messageContract}
        onChange={(value) => onChange('messageContract', value)}
      />
      <TypeContractsField
        value={form.typeContracts}
        onChange={(value) => onChange('typeContracts', value)}
        taskTypes={capabilityTags}
      />
      <input
        aria-label="默认工作目录"
        placeholder="默认工作目录，如 /Users/xiaobin/.catpaw/desk_default_workspace"
        value={form.workingDirectory}
        onChange={(e) => onChange('workingDirectory', e.target.value)}
        className="h-11 rounded-xl bg-current/8 px-4 font-mono text-xs outline-none placeholder:opacity-50"
      />
      <textarea
        aria-label="System Prompt"
        placeholder="System Prompt：定义该 agent 的角色与输出约束"
        value={form.systemPrompt}
        onChange={(e) => onChange('systemPrompt', e.target.value)}
        rows={3}
        className="rounded-xl bg-current/8 px-4 py-3 text-sm outline-none placeholder:opacity-50"
      />
    </>
  )
}

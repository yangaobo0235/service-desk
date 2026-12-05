import { attachmentFileLink, listAttachments } from './attachmentApi'
import { array, choices, record, text } from '../validation'

/** 随单沟通摘录是由上传人提供的公开 JSON 附件。私有助手消息沿 AI 接口读取。 @author yangaobo */
export const dialogueFileName = '工单沟通记录.json'
export function decodeDialogue(value: unknown) {
  const doc = record(value)
  if (doc.format !== 'service-desk.dialogue.v1')
    throw new Error('无法识别这份沟通记录的格式')
  const source = choices('SIMULATION', 'SHARED')(doc.source)
  const messages = array((row) => {
    const m = record(row)
    return {
      speaker: choices('REQUESTER', 'SUPPORT')(m.speaker),
      text: text(m.text),
    }
  })(doc.messages)
  if (
    !messages.length ||
    messages.length > 200 ||
    messages.some((m) => !m.text.trim() || m.text.length > 5000)
  ) {
    throw new Error('沟通记录的条数或正文长度有误')
  }
  return { source, messages }
}
export type SharedDialogue = ReturnType<typeof decodeDialogue>

/** 使用同源、受工单权限保护的原件入口，不缓存和执行附件内容。 */
export async function readDialogue(
  ticketId: string,
  attachmentId: string,
  signal: AbortSignal,
) {
  const response = await fetch(attachmentFileLink(ticketId, attachmentId), {
    signal: AbortSignal.any([signal, AbortSignal.timeout(15_000)]),
    credentials: 'same-origin',
    cache: 'no-store',
  })
  if (!response.ok) throw new Error('这份沟通记录暂时无法读取，请刷新后重试')
  return decodeDialogue(await response.json())
}

/** 附件分页中查找全部可读的随单摘录，同时保留附件列表本身的权限边界。 */
export async function listDialogues(ticketId: string, signal: AbortSignal) {
  const archives = []
  let pageNum = 1
  do {
    const page = await listAttachments(ticketId, pageNum, signal)
    archives.push(
      ...page.records.filter(
        (a) =>
          a.visibility === 'PUBLIC' &&
          a.status === 'READY' &&
          a.contentFormat === 'JSON' &&
          a.originalFileName === dialogueFileName,
      ),
    )
    if (
      BigInt(pageNum * page.pageSize) >= BigInt(page.total) ||
      !page.records.length
    )
      break
    pageNum++
  } while (!signal.aborted)
  return archives
}

import {
  array,
  bool,
  choices,
  decimal,
  identifier,
  integer,
  nullable,
  record,
  text,
} from '../validation'
import { supportContext, type SupportContextForm } from '../support/types'

export const status = choices(
  'SUBMITTED',
  'PROCESSING',
  'WAITING_CUSTOMER',
  'WAITING_EXTERNAL',
  'RESOLVED',
  'CLOSED',
  'CANCELLED',
)
export const impactLabels = {
  UNKNOWN: '待核实',
  INTERRUPTED: '授课中断',
  DEGRADED: '仍可授课，部分受影响',
  TEMPORARILY_RESTORED: '已采用临时措施继续授课',
  NORMAL: '教学正常',
} as const
export type TeachingImpact = keyof typeof impactLabels
const impact = choices(
  'UNKNOWN',
  'INTERRUPTED',
  'DEGRADED',
  'TEMPORARILY_RESTORED',
  'NORMAL',
)
function faultTarget(value: unknown) {
  const t = record(value)
  return {
    location: text(t.location),
    stationCode: nullable(text)(t.stationCode),
    functionKey: text(t.functionKey),
    trigger: text(t.trigger),
    expected: text(t.expected),
  }
}
export type TicketStatus = ReturnType<typeof status>
export const statusNames: Record<TicketStatus, string> = {
  SUBMITTED: '待受理',
  PROCESSING: '处理中',
  WAITING_CUSTOMER: '待补充',
  WAITING_EXTERNAL: '等待外部反馈',
  RESOLVED: '待确认',
  CLOSED: '已结单',
  CANCELLED: '已取消',
}
/** 页面消费明确投影，额外服务端字段不进入编辑表单。 @author yangaobo */
export function ticket(v: unknown) {
  const o = record(v)
  return {
    id: identifier(o.id),
    ticketNo: text(o.ticketNo),
    customerId: identifier(o.customerId),
    requesterId: identifier(o.requesterId),
    title: text(o.title),
    symptom: text(o.symptom),
    attemptedActions: nullable(text)(o.attemptedActions),
    serviceItemId: nullable(identifier)(o.serviceItemId),
    deviceId: nullable(identifier)(o.deviceId),
    status: status(o.status),
    priority: choices('NORMAL', 'HIGH')(o.priority),
    assigneeId: nullable(identifier)(o.assigneeId),
    teachingImpact: impact(o.teachingImpact ?? 'UNKNOWN'),
    workaround: nullable(text)(o.workaround ?? null),
    faultTarget: nullable(faultTarget)(o.faultTarget ?? null),
    targetDigest: nullable(text)(o.targetDigest ?? null),
    repairRound: integer(o.repairRound ?? 1),
    retestOutcome: nullable(choices('PASS', 'FAIL', 'INCONCLUSIVE'))(
      o.retestOutcome ?? null,
    ),
    rowVersion: decimal(o.rowVersion),
    diagnosisContextVersion: decimal(o.diagnosisContextVersion),
    eventSequence: decimal(o.eventSequence),
    waitReason: nullable(text)(o.waitReason),
    followUpAt: nullable(text)(o.followUpAt),
    waitCycle: integer(o.waitCycle),
    followUpNotifiedAt: nullable(text)(o.followUpNotifiedAt),
    createdAt: text(o.createdAt),
    updatedAt: text(o.updatedAt),
    acceptanceDueAt: text(o.acceptanceDueAt),
    confirmationDueAt: nullable(text)(o.confirmationDueAt),
    resolutionType: nullable(
      choices('RESTORED', 'GUIDANCE', 'REFERRED', 'LEGACY_UNKNOWN'),
    )(o.resolutionType),
    closureReason: nullable(
      choices('CUSTOMER_CONFIRMED', 'CONFIRMATION_TIMEOUT', 'LEGACY_UNKNOWN'),
    )(o.closureReason),
    supportContext: supportContext(o.supportContext),
    serviceAreaCode: nullable(text)(o.serviceAreaCode),
    serviceLocation: nullable(text)(o.serviceLocation),
    onsiteEligible: bool(o.onsiteEligible),
  }
}
export type Ticket = ReturnType<typeof ticket>
export function ticketEvent(v: unknown) {
  const o = record(v)
  return {
    id: identifier(o.id),
    sequenceNumber: decimal(o.sequenceNumber),
    actorId: nullable(identifier)(o.actorId ?? null),
    eventType: text(o.eventType),
    visibility: choices('PUBLIC', 'INTERNAL')(o.visibility),
    content: nullable(text)(o.content),
    createdAt: text(o.createdAt),
    toStatus: nullable(status)(o.toStatus),
  }
}
export type TicketEvent = ReturnType<typeof ticketEvent>
export function detail(v: unknown) {
  const o = record(v)
  return {
    ticket: ticket(o.ticket),
    events: array(ticketEvent)(o.events),
    requesterTaskId: nullable(identifier)(o.requesterTaskId ?? null),
  }
}
export function receipt(v: unknown) {
  const o = record(v)
  return {
    eventId: nullable(identifier)(o.eventId),
    receiptId: identifier(o.receiptId),
    actionType: text(o.actionType),
    clientActionId: identifier(o.clientActionId),
    ticketRowVersion: decimal(o.ticketRowVersion),
    bookingId: nullable(identifier)(o.bookingId),
    bookingStatus: nullable(text)(o.bookingStatus),
    bookingRowVersion: nullable(decimal)(o.bookingRowVersion),
    attachmentId: nullable(identifier)(o.attachmentId),
    attachmentStatus: nullable(choices('READY', 'DELETED'))(o.attachmentStatus),
    attachmentRowVersion: nullable(decimal)(o.attachmentRowVersion),
    redactionVersion: nullable(decimal)(o.redactionVersion),
    aiUseAllowed: nullable(bool)(o.aiUseAllowed),
    resultCode: choices('APPLIED', 'SOLD_OUT', 'SLOT_CLOSED')(o.resultCode),
    sourceDraftId: nullable(identifier)(o.sourceDraftId),
    sourceDraftRootId: nullable(identifier)(o.sourceDraftRootId),
    ticketId: identifier(o.ticketId),
    sequenceNumber: decimal(o.sequenceNumber),
    toStatus: status(o.toStatus),
  }
}
export function overview(v: unknown) {
  const o = record(v)
  return {
    submitted: decimal(o.submitted),
    processing: decimal(o.processing),
    waitingCustomer: decimal(o.waitingCustomer),
    waitingExternal: decimal(o.waitingExternal),
    resolved: decimal(o.resolved),
    overdue: decimal(o.overdue),
    triage: decimal(o.triage),
    customerConfirmed: decimal(o.customerConfirmed),
    confirmationTimeout: decimal(o.confirmationTimeout),
  }
}
export type Overview = ReturnType<typeof overview>
export function notification(v: unknown) {
  const o = record(v)
  return {
    id: identifier(o.id),
    ticketId: identifier(o.ticketId),
    title: text(o.title),
    eventType: text(o.eventType),
    createdAt: text(o.createdAt),
    readAt: nullable(text)(o.readAt),
  }
}
export type Notification = ReturnType<typeof notification>
export interface TicketCreateForm {
  roomId?: string | null
  teachingImpact?: TeachingImpact
  workaround?: string | null
  clientRequestId: string
  serviceItemId: string | null
  deviceId: string | null
  title: string
  symptom: string
  attemptedActions: string | null
  supportContext: SupportContextForm
  serviceAreaCode: string | null
  serviceLocation: string | null
  sourceDraftId: string | null
  sourceDraftRootId: string | null
  contentSha256: string | null
}
export interface ActionForm {
  clientActionId: string
  rowVersion: string
}
export type TicketAction =
  | {
      name: 'teaching-impact'
      form: ActionForm & {
        teachingImpact: TeachingImpact
        workaround: string | null
      }
    }
  | {
      name: 'retests'
      form: ActionForm & {
        targetDigest: string
        observed: string
        outcome: 'PASS' | 'FAIL' | 'INCONCLUSIVE'
        repairRound: number
        diagnosisContextVersion: string
      }
    }
  | { name: 'accept' | 'confirm'; form: ActionForm }
  | {
      name: 'supplements' | 'unresolved' | 'cancel' | 'end-wait'
      form: ActionForm & { content: string }
    }
  | {
      name: 'wait-external' | 'follow-up'
      form: ActionForm & { content: string; followUpAt: string }
    }
  | {
      name: 'request-information'
      form: ActionForm & {
        content: string
        followUpAt: string
        sourceDraftId?: string
        sourceDraftRootId?: string
        contentSha256?: string
      }
    }
  | {
      name: 'assign' | 'reassign'
      form: ActionForm & { assigneeId: string; reason: string }
    }
  | {
      name: 'priority'
      form: ActionForm & { priority: 'NORMAL' | 'HIGH'; reason: string }
    }
  | {
      name: 'comments'
      form: ActionForm & {
        content: string
        visibility: 'PUBLIC' | 'INTERNAL'
        sourceDraftId: string | null
        sourceDraftRootId: string | null
        contentSha256: string | null
      }
    }
  | {
      name: 'resolve'
      form: ActionForm & {
        content: string
        resolutionType: 'RESTORED' | 'GUIDANCE' | 'REFERRED'
        referralTarget: string | null
        sourceDraftId: string | null
        sourceDraftRootId: string | null
        contentSha256: string | null
      }
    }
  | {
      name: 'context'
      form: ActionForm & {
        faultTarget?: ReturnType<typeof faultTarget>
        serviceItemId: string | null
        supportContext: SupportContextForm
        serviceAreaCode: string | null
        serviceLocation: string | null
        reason: string
      }
    }

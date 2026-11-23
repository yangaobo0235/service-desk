import { request } from '../http'
import { identifier, page, record, text, decimal, choices } from '../validation'
import {
  serviceItem,
  productModel,
  device,
  type Category,
  type ServiceItem,
} from '../support/types'

export interface ServiceCreateForm {
  clientActionId: string
  serviceCode: string
  category: Category
  serviceName: string
  supportScope: string
  roomScope: ServiceItem['roomScope']
  dutyQueue: ServiceItem['dutyQueue']
  onsiteSupported: boolean
  reason: string
}
export interface ServiceUpdateForm {
  id: string
  rowVersion: string
  clientActionId: string
  serviceName: string
  supportScope: string
  roomScope: ServiceItem['roomScope']
  dutyQueue: ServiceItem['dutyQueue']
  onsiteSupported: boolean
  reason: string
}
export interface StatusForm {
  id: string
  rowVersion: string
  clientActionId: string
  reason: string
}
export const modelCategories = {
  COMPUTER: '终端',
  DISPLAY: '显示设备',
  AV_CONTROLLER: '影音中控',
  AUDIO: '音频设备',
  PERIPHERAL: '外设',
  NETWORK_DEVICE: '网络设备',
} as const
export interface ModelForm {
  category: keyof typeof modelCategories
  brand: string
  modelName: string
  supportedSystems: string | null
}
export interface DeviceForm {
  roomId: string
  stationCode: string | null
  clientActionId: string
  reason: string
  customerId: string
  productModelId: string
  assetCode: string
  serialNumber: string | null
  location: string | null
  serviceAreaCode: string | null
}
function serviceEvent(v: unknown) {
  const o = record(v)
  return {
    id: identifier(o.id),
    eventType: text(o.eventType),
    actorId: identifier(o.actorId),
    createdAt: text(o.createdAt),
    details: JSON.stringify(record(o.details), null, 2),
  }
}
export type ServiceEvent = ReturnType<typeof serviceEvent>
/** 目录与资格分别授权，变更沿原动作键与版本调用。 @author yangaobo */
export const listItems = (
  pageNum: number,
  csrf: string,
  signal?: AbortSignal,
) =>
  request('admin/service-item/list', page(serviceItem), {
    body: { pageNum, pageSize: 100 },
    csrf,
    signal,
  })
export const createItem = (body: ServiceCreateForm, csrf: string) =>
  request('admin/service-item/add', serviceItem, { body, csrf })
export const updateItem = (body: ServiceUpdateForm, csrf: string) =>
  request('admin/service-item/update', serviceItem, { body, csrf })
export const disableItem = (body: StatusForm, csrf: string) =>
  request('admin/service-item/disable', serviceItem, { body, csrf })
export const listServiceEvents = (
  resource: 'service-item' | 'teaching-space' | 'device',
  id: string,
  pageNum: number,
  csrf: string,
  signal?: AbortSignal,
) =>
  request(`admin/${resource}/events`, page(serviceEvent), {
    body: { id, pageNum },
    csrf,
    signal,
  })
export const listModels = (
  pageNum: number,
  csrf: string,
  signal?: AbortSignal,
) =>
  request('admin/product-model/list', page(productModel), {
    body: { pageNum, pageSize: 100 },
    csrf,
    signal,
  })
export const createModel = (body: ModelForm, csrf: string) =>
  request('admin/product-model/add', productModel, { body, csrf })
export const updateModel = (
  body: Omit<ModelForm, 'category'> & { id: string; rowVersion: string },
  csrf: string,
) => request('admin/product-model/update', productModel, { body, csrf })
export const disableModel = (id: string, rowVersion: string, csrf: string) =>
  request('admin/product-model/disable', productModel, {
    body: { id, rowVersion },
    csrf,
  })
export const listDevices = (
  customerId: string | null,
  pageNum: number,
  csrf: string,
  signal?: AbortSignal,
) =>
  request('admin/device/list', page(device), {
    body: { customerId, pageNum },
    csrf,
    signal,
  })
export const createDevice = (body: DeviceForm, csrf: string) =>
  request('admin/device/add', device, { body, csrf })
export const updateDevice = (
  body: Omit<DeviceForm, 'customerId' | 'productModelId'> & {
    id: string
    rowVersion: string
  },
  csrf: string,
) => request('admin/device/update', device, { body, csrf })
export const retireDevice = (body: StatusForm, csrf: string) =>
  request('admin/device/retire', device, { body, csrf })

/** 维护场所时保留学校和版本，分页范围由 ticket 核验。 */
function space(value: unknown) {
  const row = record(value)
  return {
    id: identifier(row.id),
    schoolId: identifier(row.schoolId),
    roomCode: text(row.roomCode),
    roomKind: choices('MULTIMEDIA_CLASSROOM', 'COMPUTER_LAB')(row.roomKind),
    campusName: text(row.campusName),
    buildingName: text(row.buildingName),
    roomLabel: text(row.roomLabel),
    serviceAreaCode: text(row.serviceAreaCode),
    status: choices('ACTIVE', 'RETIRED')(row.status),
    rowVersion: decimal(row.rowVersion),
  }
}
export type Space = ReturnType<typeof space>
export const listSpaces = (
  customerId: string,
  pageNum: number,
  csrf: string,
  signal?: AbortSignal,
) =>
  request('admin/teaching-space/list', page(space), {
    body: { customerId, pageNum, pageSize: 20 },
    csrf,
    signal,
  })
export const saveSpace = (
  action: 'add' | 'update' | 'retire',
  body: object,
  csrf: string,
) => request('admin/teaching-space/' + action, space, { body, csrf })

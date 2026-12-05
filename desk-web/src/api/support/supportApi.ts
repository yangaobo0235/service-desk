import { request, query } from '../http'
import { page, record, identifier, text, choices } from '../validation'
import { device, entitledService, productModel } from './types'
/** 支持范围按后端当前有效资格返回，设备是可选资产。 @author yangaobo */
export const listServices = (
  customerId?: string,
  signal?: AbortSignal,
  pageNum = 1,
) =>
  request(
    `tickets/service-items${query({ customerId, pageNum, pageSize: 100 })}`,
    page(entitledService),
    { signal },
  )
export const listDevices = (
  customerId?: string,
  signal?: AbortSignal,
  pageNum = 1,
) =>
  request(
    `tickets/devices${query({ customerId, pageNum, pageSize: 100 })}`,
    page(device),
    { signal },
  )
export const listModels = (signal?: AbortSignal) =>
  request('tickets/product-models?pageSize=100', page(productModel), { signal })

/** 读取当前学校的教学场所。 */
export const listRooms = (pageNum = 1, signal?: AbortSignal) =>
  request(
    'tickets/teaching-spaces' + query({ pageNum, pageSize: 100 }),
    page((v) => {
      const r = record(v)
      return {
        id: identifier(r.id),
        label: `${text(r.campusName)} · ${text(r.buildingName)} ${text(r.roomLabel)}（${text(r.roomCode)}）`,
        area: text(r.serviceAreaCode),
        kind: choices('MULTIMEDIA_CLASSROOM', 'COMPUTER_LAB')(r.roomKind),
      }
    }),
    { signal },
  )

/** 已知场所类型时只展示该处可受理的服务。 */
export function servicesForRoom(
  services: ReturnType<typeof entitledService>[],
  room?: Awaited<ReturnType<typeof listRooms>>['records'][number],
) {
  return room
    ? services.filter(
        ({ item }) => item.roomScope === 'BOTH' || item.roomScope === room.kind,
      )
    : services
}

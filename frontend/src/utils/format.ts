import DOMPurify from 'dompurify'
import { marked } from 'marked'

export function money(value: number | string | null | undefined): string {
  const amount = Number(value || 0)
  return `¥${amount.toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })}`
}

export function dateTime(value: string | number | Date | null | undefined): string {
  if (!value) return '--'
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

export function safeMarkdown(source: string): string {
  const raw = marked.parse(source || '', { async: false }) as string
  return DOMPurify.sanitize(raw, {
    USE_PROFILES: { html: true },
    FORBID_TAGS: ['script', 'iframe', 'object', 'embed', 'style'],
    FORBID_ATTR: ['onerror', 'onload', 'onclick']
  })
}

export function orderStatus(status: number): string {
  return ({
    0: '待支付',
    1: '待发货',
    2: '已取消',
    3: '已完成',
    4: '已发货',
    5: '售后中',
    6: '退款中',
    7: '已退款',
    8: '退货中',
    9: '部分退款'
  } as Record<number, string>)[status] || '未知状态'
}

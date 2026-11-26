import { describe, expect, it } from 'vitest'
import { dateTime, money, orderStatus, safeMarkdown } from '../src/utils/format'

describe('format helpers', () => {
  it('formats money and order status for the UI', () => {
    expect(money(1299.5)).toContain('1,299.50')
    expect(orderStatus(4)).toBe('已发货')
    expect(orderStatus(7)).toBe('已退款')
    expect(orderStatus(8)).toBe('退货中')
    expect(orderStatus(9)).toBe('部分退款')
    expect(dateTime(null)).toBe('--')
  })

  it('sanitizes model markdown before rendering', () => {
    const html = safeMarkdown('**安全**<script>alert(1)</script>')
    expect(html).toContain('<strong>安全</strong>')
    expect(html).not.toContain('<script')
    expect(html).not.toContain('alert(1)')
  })
})

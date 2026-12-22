/**
 * 训练安排 / 训练会话页面共用的展示工具。
 * 仅做纯函数处理，不发起请求。
 */

export const WEEKDAYS = [
  { value: 1, label: '周一', short: '一' },
  { value: 2, label: '周二', short: '二' },
  { value: 3, label: '周三', short: '三' },
  { value: 4, label: '周四', short: '四' },
  { value: 5, label: '周五', short: '五' },
  { value: 6, label: '周六', short: '六' },
  { value: 7, label: '周日', short: '日' },
]

export const SCHEDULE_STATUS = {
  0: { label: '未开始', type: 'info', effect: 'plain' },
  1: { label: '进行中', type: 'success', effect: 'light' },
  2: { label: '已完成', type: 'success', effect: 'plain' },
  3: { label: '部分完成', type: 'warning', effect: 'light' },
  4: { label: '已跳过', type: 'danger', effect: 'plain' },
}

export const SESSION_STATUS = {
  0: { label: '进行中', type: 'success', effect: 'light' },
  1: { label: '已完成', type: 'success', effect: 'plain' },
  2: { label: '已中断', type: 'danger', effect: 'plain' },
  3: { label: '已暂停', type: 'warning', effect: 'light' },
}

export function scheduleStatusMeta(status) {
  return SCHEDULE_STATUS[status] || { label: '未知', type: 'info', effect: 'plain' }
}

export function sessionStatusMeta(status) {
  return SESSION_STATUS[status] || { label: '未知', type: 'info', effect: 'plain' }
}

export function weekdayLabel(day) {
  const found = WEEKDAYS.find((d) => d.value === Number(day))
  return found ? found.label : '-'
}

/** yyyy-MM-dd（本地时区，避免 toISOString 的 UTC 偏移） */
export function dateToStr(date) {
  if (!date) return ''
  const d = date instanceof Date ? date : parseDate(date)
  if (!d || Number.isNaN(d.getTime())) return ''
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

/** 兼容后端返回的 yyyy-MM-dd、yyyy-MM-dd HH:mm:ss 与 Date */
export function parseDate(value) {
  if (!value) return null
  if (value instanceof Date) return value
  const text = String(value).trim()
  const dateTime = text.match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2}))?/)
  if (dateTime) {
    return new Date(
      Number(dateTime[1]),
      Number(dateTime[2]) - 1,
      Number(dateTime[3]),
      Number(dateTime[4]),
      Number(dateTime[5]),
      Number(dateTime[6] || 0)
    )
  }
  const dateOnly = text.match(/^(\d{4})-(\d{2})-(\d{2})$/)
  if (dateOnly) {
    return new Date(Number(dateOnly[1]), Number(dateOnly[2]) - 1, Number(dateOnly[3]))
  }
  const parsed = new Date(text)
  return Number.isNaN(parsed.getTime()) ? null : parsed
}

/** 列表中的日期统一显示 yyyy-MM-dd */
export function formatDate(value) {
  if (!value) return '-'
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}/.test(value)) {
    return value.slice(0, 10)
  }
  const date = parseDate(value)
  return date ? dateToStr(date) : '-'
}

/** yyyy-MM-dd HH:mm（用于会话开始/结束时间） */
export function formatDateTime(value) {
  if (!value) return '-'
  const date = parseDate(value)
  if (!date) return String(value)
  const hh = String(date.getHours()).padStart(2, '0')
  const mm = String(date.getMinutes()).padStart(2, '0')
  return `${dateToStr(date)} ${hh}:${mm}`
}

/** 秒 -> mm:ss / hh:mm:ss */
export function formatClock(seconds) {
  const total = Math.max(0, Math.floor(Number(seconds) || 0))
  const h = Math.floor(total / 3600)
  const m = Math.floor((total % 3600) / 60)
  const s = total % 60
  const mm = String(m).padStart(2, '0')
  const ss = String(s).padStart(2, '0')
  return h > 0 ? `${String(h).padStart(2, '0')}:${mm}:${ss}` : `${mm}:${ss}`
}

/** 时长文案：1小时20分 / 20分30秒 */
export function formatDuration(seconds) {
  if (seconds === null || seconds === undefined || seconds === '') return '-'
  const total = Math.max(0, Math.floor(Number(seconds) || 0))
  if (total < 60) return `${total}秒`
  const h = Math.floor(total / 3600)
  const m = Math.floor((total % 3600) / 60)
  if (h > 0) return `${h}小时${m > 0 ? m + '分' : ''}`
  return `${m}分${total % 60 > 0 ? (total % 60) + '秒' : ''}`
}

export function todayStr() {
  return dateToStr(new Date())
}

export function addDaysStr(base, days) {
  const date = parseDate(base)
  if (!date) return ''
  const next = new Date(date.getFullYear(), date.getMonth(), date.getDate() + Number(days || 0))
  return dateToStr(next)
}

/** ISO 周几：周一=1 ... 周日=7 */
export function isoWeekday(value) {
  const date = value ? parseDate(value) : new Date()
  if (!date) return 1
  const day = date.getDay()
  return day === 0 ? 7 : day
}

/** 包含指定日期的周一 */
export function startOfWeek(value) {
  const date = value ? parseDate(value) : new Date()
  if (!date) return new Date()
  const day = isoWeekday(date)
  return new Date(date.getFullYear(), date.getMonth(), date.getDate() - (day - 1))
}

/** 返回一周 7 天：{ date, weekday, label, dateLabel, isToday } */
export function weekDates(anchor) {
  const monday = startOfWeek(anchor)
  const today = todayStr()
  return WEEKDAYS.map((item, index) => {
    const date = new Date(monday.getFullYear(), monday.getMonth(), monday.getDate() + index)
    const dateStr = dateToStr(date)
    return {
      ...item,
      date: dateStr,
      dateLabel: dateStr.slice(5),
      isToday: dateStr === today,
    }
  })
}

/** 创建空训练安排表单 */
export function createEmptyScheduleForm() {
  return {
    scheduleName: '',
    description: '',
    trainingGoal: '',
    startDate: todayStr(),
    endDate: addDaysStr(todayStr(), 27),
    periodWeeks: 4,
    weeklyFrequency: 3,
    status: 1,
    isPrimary: 0,
    remark: '',
    items: [],
  }
}

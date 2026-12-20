export const learningStatuses = [
  { value: 'IN_PROGRESS', label: '학습 중' },
  { value: 'REVIEWING', label: '복습 중' },
  { value: 'COMPLETED', label: '완료' },
]

export function learningStatusLabel(value) {
  return learningStatuses.find(status => status.value === value)?.label || '학습 중'
}

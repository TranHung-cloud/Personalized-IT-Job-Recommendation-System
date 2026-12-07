/** Calendar date in the user's timezone, suitable for a native date input. */
export function localDateValue(date = new Date()): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

/** API deadlines are ISO date-only values; avoid parsing them as UTC instants. */
export function jobDeadline(value: string | null, today = new Date()) {
  if (!value) return { label: "Chưa cập nhật", expired: false };
  const [year, month, day] = value.split("-");
  return {
    label: `${day}/${month}/${year}`,
    expired: value < localDateValue(today),
  };
}

/** Employment dates are selected by month; an empty end month means still employed. */
export function workExperienceEndError(endAt: string | null, startAt: string): string {
  if (!endAt) return "";
  if (endAt > localDateValue().slice(0, 7)) {
    return "Thời gian kết thúc làm việc không được lớn hơn hiện tại. Vui lòng chọn tháng hiện tại hoặc trước đó.";
  }
  if (startAt && endAt < startAt) {
    return "Thời gian kết thúc làm việc không được trước thời gian bắt đầu.";
  }
  return "";
}

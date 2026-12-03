export function normalizeSearch(value) {
  return String(value ?? '').toLocaleLowerCase('vi-VN').normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd').trim().replace(/\s+/g, ' ');
}

export function matchesSearch(value, query) {
  return normalizeSearch(value).includes(normalizeSearch(query));
}

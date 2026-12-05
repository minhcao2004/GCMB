export const vatProfiles = {
  FNB: [
    ['FNB_STANDARD', 'F&B thuộc diện giảm VAT — 8%'],
    ['FNB_EXCLUDED', 'Bia/rượu, nước giải khát >5g đường/100ml, hàng không được giảm — 10%'],
  ],
  SURCHARGE: [
    ['FEE_SERVICE', 'Phụ thu gắn với dịch vụ giải trí — 8%'],
    ['FEE_COMPENSATION', 'Bồi thường bằng tiền — chứng từ thu riêng, không gộp hóa đơn GTGT'],
  ],
};

export function VatProfileSelect({ category, value, onChange, label, disabled }) {
  return <label className="co-vat-profile">
    <span>{label}</span>
    <select required value={value || ''} onChange={(event) => onChange(event.target.value)} disabled={disabled}>
      <option value="">Chọn phân loại thuế</option>
      {(vatProfiles[category] || []).map(([key, text]) => <option key={key} value={key}>{text}</option>)}
    </select>
  </label>;
}

export default function CheckoutVatSelection({ data, selected, onChange, disabled, error, busy }) {
  if (!data.vatRequired) return null;
  const manual = data.lines.filter((line) => line.category !== 'ROOM' && !line.vatProfile);
  return <section className="co-card co-vat-selection" aria-label="Thông tin VAT">
    <h2>Thông tin VAT</h2>
    <p>{data.vatPolicy?.priceBasis === 'INCLUSIVE'
      ? 'Giá phòng, đồ ăn, thức uống và phụ thu dịch vụ đã bao gồm VAT. Phân loại thuế để lập hóa đơn GTGT khi khách yêu cầu.'
      : 'Giá phòng đã bao gồm VAT. Phân loại thuế của F&B và phụ thu để chốt số tiền.'}</p>
    {manual.map((line) => <VatProfileSelect key={line.taxKey} category={line.category}
      label={`Phân loại thuế: ${line.description}`} value={selected[line.taxKey]}
      onChange={(value) => onChange({ ...selected, [line.taxKey]: value })} disabled={disabled} />)}
    <small>Nếu chưa xác định loại hàng, dừng để kế toán đối chiếu. Khoản bồi thường bằng tiền dùng chứng từ thu riêng.</small>
    {busy && <p role="status">Đang kiểm tra thông tin VAT…</p>}
    {error && <p className="co-warning" role="alert">{error}</p>}
  </section>;
}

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

export default function CheckoutVatSelection({ data, category, selected, onChange, disabled }) {
  if (!data.vatRequired) return null;
  return data.lines
    .filter((line) => line.category === category && !line.vatProfile)
    .map((line) => (
      <VatProfileSelect
        key={line.taxKey}
        category={category}
        label={`Phân loại thuế: ${line.description}`}
        value={selected[line.taxKey]}
        onChange={(value) => onChange({ ...selected, [line.taxKey]: value })}
        disabled={disabled}
      />
    ));
}

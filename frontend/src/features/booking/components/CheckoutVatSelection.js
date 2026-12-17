const surchargeVatProfiles = [
  ['FEE_SERVICE', 'Phụ thu gắn với dịch vụ giải trí — 8%'],
  ['FEE_COMPENSATION', 'Bồi thường bằng tiền — chứng từ thu riêng, không gộp hóa đơn GTGT'],
];

export function SurchargeVatSelect({ value, onChange, label, disabled }) {
  return <label className="co-vat-profile">
    <span>{label}</span>
    <select required value={value || ''} onChange={(event) => onChange(event.target.value)} disabled={disabled}>
      <option value="">Chọn phân loại thuế</option>
      {surchargeVatProfiles.map(([key, text]) => <option key={key} value={key}>{text}</option>)}
    </select>
  </label>;
}

export default function CheckoutSurchargeVatSelection({ data, selected, onChange, disabled }) {
  if (!data.vatRequired) return null;
  return data.lines
    .filter((line) => line.category === 'SURCHARGE' && !line.vatProfile)
    .map((line) => (
      <SurchargeVatSelect
        key={line.taxKey}
        label={`Phân loại thuế: ${line.description}`}
        value={selected[line.taxKey]}
        onChange={(value) => onChange({ ...selected, [line.taxKey]: value })}
        disabled={disabled}
      />
    ));
}

// 热敏面单语言：条码式细高黑块，仅登录页与办理页草稿单头/页脚（MASTER 材质一节）
// widths 用宽度节奏模拟条码，不携带真实编码含义
const HEAD_WIDTHS = [2, 1, 3, 1, 1, 2, 4, 1, 2, 1, 3, 2, 1, 1, 2, 3, 1, 2];
const FOOT_WIDTHS = [3, 1, 1, 2, 4, 1, 2, 1, 1, 3, 2, 1, 2, 1, 4, 1, 1, 2, 3, 1];

export function BarcodeStrip({ variant = 'head' }: { variant?: 'head' | 'foot' }) {
  const widths = variant === 'head' ? HEAD_WIDTHS : FOOT_WIDTHS;
  return (
    <span className={variant === 'head' ? 'draft-barcode' : 'fbarcode'} aria-hidden="true">
      {widths.map((width, index) => (
        <i key={index} style={{ width }} />
      ))}
    </span>
  );
}

export function LoginBarcode() {
  const widths = [3, 1, 2, 1, 1, 4, 2, 1, 3, 1, 1, 2, 4, 1, 2, 2, 1, 3, 1, 2, 1, 1];
  return (
    <span className="login-photo-barcode" aria-hidden="true">
      {widths.map((width, index) => (
        <i key={index} style={{ width }} />
      ))}
    </span>
  );
}

import * as Dialog from '@radix-ui/react-dialog';

export function ConfirmDialog({ open, title, description, confirmText = '确认', danger = false, onConfirm, onCancel }: {
  open: boolean;
  title: string;
  description: string;
  confirmText?: string;
  danger?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}) {
  return (
    <Dialog.Root open={open} onOpenChange={(next) => { if (!next) onCancel(); }}>
      <Dialog.Portal>
        <Dialog.Overlay className="dialog-overlay" />
        <Dialog.Content className="dialog-content">
          <Dialog.Title className="dialog-title">{title}</Dialog.Title>
          <Dialog.Description className="dialog-description">{description}</Dialog.Description>
          <div className="dialog-actions">
            <button type="button" className="button secondary" onClick={onCancel}>取消</button>
            <button type="button" className={danger ? 'button danger' : 'button accent'} onClick={onConfirm}>{confirmText}</button>
          </div>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}

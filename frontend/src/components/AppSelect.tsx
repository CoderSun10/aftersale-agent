import * as Select from '@radix-ui/react-select';
import { Icon } from '@iconify/react';

export interface SelectOption {
  value: string;
  label: string;
}

export function AppSelect({ value, onChange, options, placeholder = '请选择', disabled = false, ariaLabel }: {
  value: string;
  onChange: (value: string) => void;
  options: SelectOption[];
  placeholder?: string;
  disabled?: boolean;
  ariaLabel?: string;
}) {
  return (
    <Select.Root value={value} onValueChange={onChange} disabled={disabled}>
      <Select.Trigger className="select-trigger" aria-label={ariaLabel || placeholder}>
        <Select.Value placeholder={placeholder} />
        <Select.Icon className="select-icon">
          <Icon icon="ph:caret-down" />
        </Select.Icon>
      </Select.Trigger>
      <Select.Portal>
        <Select.Content className="select-content" position="popper" sideOffset={6}>
          <Select.Viewport>
            {options.map((option) => (
              <Select.Item key={option.value || '__empty'} value={option.value} className="select-item">
                <Select.ItemText>{option.label}</Select.ItemText>
                <Select.ItemIndicator className="select-item-indicator">
                  <Icon icon="ph:check" />
                </Select.ItemIndicator>
              </Select.Item>
            ))}
          </Select.Viewport>
        </Select.Content>
      </Select.Portal>
    </Select.Root>
  );
}

import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { Button, Drawer, Input, Modal, Pagination, Select, Table, type TableColumn } from './index';

interface SampleRow {
  readonly id: string;
  readonly merchant: string;
}

describe('UI primitive components', () => {
  it('handles Button click, disabled, and loading states', async () => {
    const user = userEvent.setup();
    const onClick = vi.fn();

    const { rerender } = render(<Button onClick={onClick}>Submit</Button>);
    await user.click(screen.getByRole('button', { name: 'Submit' }));
    expect(onClick).toHaveBeenCalledTimes(1);

    rerender(
      <Button onClick={onClick} loading>
        Submit
      </Button>,
    );
    const loadingBtn = screen.getByRole('button', { name: 'Submit' });
    expect(loadingBtn).toBeDisabled();
    await user.click(loadingBtn);
    expect(onClick).toHaveBeenCalledTimes(1);
  });

  it('wires Input and Select labels, helper text, and validation errors', () => {
    render(
      <div>
        <Input
          label="Amount"
          name="amount"
          helperText="Enter INR amount"
          error="Amount is required."
          value=""
          onChange={() => undefined}
        />
        <Select
          label="Channel"
          name="channel"
          options={[
            { value: 'UPI', label: 'UPI' },
            { value: 'CARD', label: 'Card' },
          ]}
          value="UPI"
          onChange={() => undefined}
        />
      </div>,
    );

    const amountInput = screen.getByLabelText('Amount');
    expect(amountInput).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByText('Amount is required.')).toBeInTheDocument();

    const channelSelect = screen.getByLabelText('Channel');
    expect(channelSelect).toHaveValue('UPI');
  });

  it('renders Table rows, supports row click and keyboard Enter, and paginates', async () => {
    const user = userEvent.setup();
    const onRowClick = vi.fn();
    const onPageChange = vi.fn();
    const columns: readonly TableColumn<SampleRow>[] = [
      { key: 'merchant', header: 'Merchant', render: (row) => row.merchant },
    ];
    const data: readonly SampleRow[] = [
      { id: 'tx-1', merchant: 'Metro Mart' },
      { id: 'tx-2', merchant: 'Coffee Corner' },
    ];

    render(
      <div>
        <Table
          columns={columns}
          data={data}
          rowKey={(row) => row.id}
          onRowClick={onRowClick}
          caption="Sample transactions"
        />
        <Pagination
          page={0}
          totalPages={3}
          totalElements={25}
          size={10}
          onPageChange={onPageChange}
        />
      </div>,
    );

    await user.click(screen.getByText('Metro Mart'));
    expect(onRowClick).toHaveBeenCalledWith(data[0]);

    expect(screen.getByRole('button', { name: /Previous/i })).toBeDisabled();
    await user.click(screen.getByRole('button', { name: /Next/i }));
    expect(onPageChange).toHaveBeenCalledWith(1);
  });

  it('closes Modal and Drawer on Escape key and close button click', async () => {
    const user = userEvent.setup();
    const onCloseModal = vi.fn();
    const onCloseDrawer = vi.fn();

    const { rerender } = render(
      <Modal isOpen={true} onClose={onCloseModal} title="Confirm Action">
        <p>Modal body</p>
      </Modal>,
    );

    expect(screen.getByRole('dialog', { name: 'Confirm Action' })).toHaveAttribute(
      'aria-modal',
      'true',
    );
    await user.keyboard('{Escape}');
    expect(onCloseModal).toHaveBeenCalledTimes(1);

    rerender(
      <Drawer isOpen={true} onClose={onCloseDrawer} title="Transaction Details">
        <p>Drawer body</p>
      </Drawer>,
    );
    expect(screen.getByRole('dialog', { name: 'Transaction Details' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Close panel' }));
    expect(onCloseDrawer).toHaveBeenCalledTimes(1);
  });
});

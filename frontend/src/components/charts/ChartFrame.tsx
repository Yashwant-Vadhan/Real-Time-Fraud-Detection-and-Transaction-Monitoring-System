import { Table as TableIcon } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Button, Card, EmptyState, ErrorState, Skeleton } from '../ui';

export interface ChartFrameProps {
  title: string;
  description?: string;
  action?: ReactNode;
  isLoading?: boolean;
  error?: string | null;
  onRetry?: () => void;
  isEmpty?: boolean;
  emptyTitle?: string;
  emptyDescription?: string;
  summaryText: string;
  tableContent?: ReactNode;
  chartHeightClass?: string;
  children: ReactNode;
}

export function ChartFrame({
  title,
  description,
  action,
  isLoading = false,
  error = null,
  onRetry,
  isEmpty = false,
  emptyTitle = 'No chart data yet',
  emptyDescription = 'Transactions will appear here once recorded.',
  summaryText,
  tableContent,
  chartHeightClass = 'h-72',
  children,
}: ChartFrameProps) {
  const [showTable, setShowTable] = useState(false);
  const canToggleTable = !isLoading && !error && !isEmpty && Boolean(tableContent);

  const headerAction = (
    <div className="flex items-center gap-2">
      {action}
      {canToggleTable && (
        <Button
          type="button"
          variant="ghost"
          size="sm"
          aria-expanded={showTable}
          onClick={() => setShowTable((prev) => !prev)}
        >
          <TableIcon className="h-3.5 w-3.5" aria-hidden="true" />
          {showTable ? 'Chart view' : 'Data table'}
        </Button>
      )}
    </div>
  );

  return (
    <Card title={title} description={description} action={headerAction}>
      <div className={chartHeightClass}>
        {isLoading ? (
          <div className="flex h-full flex-col justify-between gap-3 py-2">
            <Skeleton className="h-4 w-1/3" label={`Loading ${title}`} />
            <Skeleton className="h-44 w-full" />
            <Skeleton className="h-4 w-2/3" />
          </div>
        ) : error ? (
          <div className="flex h-full items-center justify-center">
            <ErrorState message={error} onRetry={onRetry} />
          </div>
        ) : isEmpty ? (
          <div className="flex h-full items-center justify-center">
            <EmptyState title={emptyTitle} description={emptyDescription} />
          </div>
        ) : showTable && tableContent ? (
          <div className="h-full overflow-auto rounded-base border border-border">
            {tableContent}
          </div>
        ) : (
          <div className="h-full w-full" role="img" aria-label={summaryText}>
            {children}
          </div>
        )}
      </div>

      {!isLoading && !error && !isEmpty && (
        <p className="mt-3 text-xs text-text-muted">{summaryText}</p>
      )}
    </Card>
  );
}

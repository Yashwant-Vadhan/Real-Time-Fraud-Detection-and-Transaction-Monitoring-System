import { ChevronLeft, ChevronRight } from 'lucide-react';
import { Button } from './Button';

export interface PaginationProps {
  page: number; // 0-based
  totalPages: number;
  totalElements: number;
  size: number;
  onPageChange: (nextPage: number) => void;
}

export function Pagination({
  page,
  totalPages,
  totalElements,
  size,
  onPageChange,
}: PaginationProps) {
  if (totalElements === 0) {
    return null;
  }

  const start = page * size + 1;
  const end = Math.min((page + 1) * size, totalElements);
  const safeTotalPages = Math.max(1, totalPages);

  return (
    <nav
      aria-label="Pagination"
      className="flex flex-wrap items-center justify-between gap-3 pt-4 text-xs text-text-muted"
    >
      <p className="tabular-money">
        Showing <span className="font-medium text-text">{start}</span>–
        <span className="font-medium text-text">{end}</span> of{' '}
        <span className="font-medium text-text">{totalElements}</span>
      </p>
      <div className="flex items-center gap-2">
        <Button
          variant="secondary"
          size="sm"
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
          icon={<ChevronLeft className="h-3.5 w-3.5" />}
        >
          Previous
        </Button>
        <span className="tabular-money px-2 text-xs font-medium text-text" aria-current="page">
          Page {page + 1} of {safeTotalPages}
        </span>
        <Button
          variant="secondary"
          size="sm"
          disabled={page + 1 >= safeTotalPages}
          onClick={() => onPageChange(page + 1)}
          icon={<ChevronRight className="h-3.5 w-3.5" />}
        >
          Next
        </Button>
      </div>
    </nav>
  );
}

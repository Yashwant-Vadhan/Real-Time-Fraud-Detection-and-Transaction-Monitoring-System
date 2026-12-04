import { Card } from '../components/ui';

export interface PlaceholderPageProps {
  title: string;
  description: string;
}

export function PlaceholderPage({ title, description }: PlaceholderPageProps) {
  return (
    <div className="space-y-4">
      <h1 className="text-xl font-semibold text-text">{title}</h1>
      <Card>
        <p className="text-sm text-text-muted">{description}</p>
      </Card>
    </div>
  );
}

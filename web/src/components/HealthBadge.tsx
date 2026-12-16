interface HealthBadgeProps {
  status: 'checking' | 'up' | 'down';
}

const LABELS: Record<HealthBadgeProps['status'], string> = {
  checking: 'Vérification…',
  up: 'API en ligne',
  down: 'API hors ligne',
};

export function HealthBadge({ status }: HealthBadgeProps) {
  return (
    <span className={`health-badge health-badge--${status}`} role="status">
      <span className="health-badge__dot" aria-hidden="true" />
      {LABELS[status]}
    </span>
  );
}

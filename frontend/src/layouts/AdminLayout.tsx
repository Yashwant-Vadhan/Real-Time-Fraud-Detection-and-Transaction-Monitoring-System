import {
  AlertTriangle,
  Briefcase,
  ClipboardList,
  LayoutDashboard,
  ListOrdered,
  Sliders,
  Users,
} from 'lucide-react';
import { SidebarShell, type NavItem } from './SidebarShell';

const ADMIN_NAV_ITEMS: readonly NavItem[] = [
  {
    to: '/admin',
    label: 'Overview',
    icon: <LayoutDashboard className="h-4 w-4" />,
    end: true,
  },
  {
    to: '/admin/transactions',
    label: 'Transactions',
    icon: <ListOrdered className="h-4 w-4" />,
  },
  {
    to: '/admin/alerts',
    label: 'Fraud Alerts',
    icon: <AlertTriangle className="h-4 w-4" />,
  },
  {
    to: '/admin/customers',
    label: 'Customers',
    icon: <Users className="h-4 w-4" />,
  },
  {
    to: '/admin/rules',
    label: 'Detection Rules',
    icon: <Sliders className="h-4 w-4" />,
  },
  {
    to: '/admin/cases',
    label: 'Fraud Cases',
    icon: <Briefcase className="h-4 w-4" />,
  },
  {
    to: '/admin/audit-logs',
    label: 'Audit Logs',
    icon: <ClipboardList className="h-4 w-4" />,
  },
];

export function AdminLayout() {
  return <SidebarShell portalLabel="Administrator Console" navItems={ADMIN_NAV_ITEMS} />;
}

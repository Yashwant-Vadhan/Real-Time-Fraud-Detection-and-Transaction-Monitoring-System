import { Activity, BellRing, LayoutDashboard, ListOrdered, UserCircle } from 'lucide-react';
import { NotificationBell } from '../components/NotificationBell';
import { SidebarShell, type NavItem } from './SidebarShell';

const CUSTOMER_NAV_ITEMS: readonly NavItem[] = [
  {
    to: '/customer',
    label: 'Personal Overview',
    icon: <LayoutDashboard className="h-4 w-4" />,
    end: true,
  },
  {
    to: '/customer/transactions',
    label: 'My Transactions',
    icon: <ListOrdered className="h-4 w-4" />,
  },
  {
    to: '/customer/alerts',
    label: 'My Alerts',
    icon: <BellRing className="h-4 w-4" />,
  },
  {
    to: '/customer/simulator',
    label: 'Transaction Simulator',
    icon: <Activity className="h-4 w-4" />,
  },
  {
    to: '/customer/profile',
    label: 'My Profile',
    icon: <UserCircle className="h-4 w-4" />,
  },
];

export function CustomerLayout() {
  return (
    <SidebarShell
      portalLabel="Customer Portal"
      navItems={CUSTOMER_NAV_ITEMS}
      headerRight={<NotificationBell />}
    />
  );
}

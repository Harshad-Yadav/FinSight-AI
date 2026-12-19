export const demoData = {
  metrics: [
    { label: 'Total balance', value: '₹2,48,560', change: '+8.2%', tone: 'positive', icon: 'wallet', note: 'vs. last month' },
    { label: 'Monthly income', value: '₹84,500', change: '+4.8%', tone: 'positive', icon: 'income', note: 'vs. last month' },
    { label: 'Monthly expenses', value: '₹52,840', change: '−2.4%', tone: 'positive', icon: 'expense', note: 'vs. last month' },
    { label: 'Monthly savings', value: '₹31,660', change: '+18.6%', tone: 'positive', icon: 'savings', note: 'vs. last month' },
    { label: 'Savings rate', value: '37.5%', change: '+5.2 pts', tone: 'positive', icon: 'rate', note: 'of monthly income' },
    { label: 'Budget usage', value: '68%', change: 'On track', tone: 'neutral', icon: 'budget', note: '₹22,160 remaining' },
  ],
  cashflow: [
    { month: 'May', income: 68000, expenses: 49200, savings: 18800 }, { month: 'Jun', income: 72000, expenses: 52800, savings: 19200 },
    { month: 'Jul', income: 70500, expenses: 48300, savings: 22200 }, { month: 'Aug', income: 78000, expenses: 55700, savings: 22300 },
    { month: 'Sep', income: 80500, expenses: 54100, savings: 26400 }, { month: 'Oct', income: 84500, expenses: 52840, savings: 31660 },
  ],
  cashflowYear: [
    { month: 'Nov', income: 64000, expenses: 48200, savings: 15800 }, { month: 'Dec', income: 66500, expenses: 53600, savings: 12900 },
    { month: 'Jan', income: 68000, expenses: 49200, savings: 18800 }, { month: 'Feb', income: 71000, expenses: 51900, savings: 19100 },
    { month: 'Mar', income: 72000, expenses: 52800, savings: 19200 }, { month: 'Apr', income: 70500, expenses: 48300, savings: 22200 },
    { month: 'May', income: 68000, expenses: 49200, savings: 18800 }, { month: 'Jun', income: 72000, expenses: 52800, savings: 19200 },
    { month: 'Jul', income: 70500, expenses: 48300, savings: 22200 }, { month: 'Aug', income: 78000, expenses: 55700, savings: 22300 },
    { month: 'Sep', income: 80500, expenses: 54100, savings: 26400 }, { month: 'Oct', income: 84500, expenses: 52840, savings: 31660 },
  ],
  categories: [
    { name: 'Food', amount: 12450, count: 32, color: '#22D3EE' },
    { name: 'Shopping', amount: 8950, count: 12, color: '#0EA5E9' },
    { name: 'Transportation', amount: 6240, count: 18, color: '#10B981' },
    { name: 'Entertainment', amount: 3200, count: 9, color: '#8B5CF6' },
    { name: 'Healthcare', amount: 4800, count: 5, color: '#F59E0B' },
    { name: 'Education', amount: 1200, count: 2, color: '#F87171' },
    { name: 'Utilities', amount: 5000, count: 3, color: '#38BDF8' },
    { name: 'Rent', amount: 9000, count: 1, color: '#64748B' },
    { name: 'Travel', amount: 1800, count: 2, color: '#34D399' },
    { name: 'Other', amount: 200, count: 2, color: '#94A3B8' },
  ],
  transactions: [
    { id: 1, name: 'Salary · Acme Technologies', category: 'Income', date: 'Oct 28, 2026', amount: 84500, type: 'income', method: 'Bank transfer', initials: 'AC', color: 'green' },
    { id: 2, name: 'BigBasket', category: 'Food', date: 'Oct 27, 2026', amount: -2140, type: 'expense', method: 'UPI', initials: 'B', color: 'orange' },
    { id: 3, name: 'Netflix', category: 'Subscriptions', date: 'Oct 26, 2026', amount: -649, type: 'expense', method: 'Credit card', initials: 'N', color: 'red' },
    { id: 4, name: 'Uber India', category: 'Transportation', date: 'Oct 25, 2026', amount: -485, type: 'expense', method: 'UPI', initials: 'U', color: 'dark' },
    { id: 5, name: 'Apollo Pharmacy', category: 'Healthcare', date: 'Oct 24, 2026', amount: -1280, type: 'expense', method: 'Credit card', initials: 'A', color: 'blue' },
  ],
  insights: [
    { icon: 'sparkles', title: 'Dining out is up this month', body: 'Food spending is 18% higher than your recent average. Three extra restaurant visits account for most of the change.', tag: 'Spending pattern', tone: 'amber' },
    { icon: 'repeat', title: 'A new recurring payment', body: 'A ₹649 charge to Netflix has appeared in each of the last three months.', tag: 'Recurring payment', tone: 'green' },
  ],
  upcoming: [
    { name: 'Home internet', provider: 'Airtel Fiber', date: 'Nov 02', amount: 999, kind: 'Utilities', icon: 'wifi' },
    { name: 'Credit card bill', provider: 'HDFC Bank', date: 'Nov 05', amount: 12480, kind: 'Card payment', icon: 'card' },
    { name: 'Netflix renewal', provider: 'Subscription', date: 'Nov 08', amount: 649, kind: 'Subscription', icon: 'play' },
  ],
  subscriptions: [
    { name: 'Netflix', plan: 'Standard', amount: 649, next: 'Nov 08', mark: 'N', color: 'red' },
    { name: 'Spotify', plan: 'Premium', amount: 119, next: 'Nov 12', mark: 'S', color: 'green' },
    { name: 'Google One', plan: '100 GB', amount: 130, next: 'Nov 16', mark: 'G', color: 'blue' },
  ],
  budgets: [
    { name: 'Food', spent: 12450, total: 18000, color: '#22D3EE' },
    { name: 'Shopping', spent: 8950, total: 12000, color: '#0EA5E9' },
    { name: 'Transportation', spent: 6240, total: 9000, color: '#10B981' },
    { name: 'Utilities', spent: 6000, total: 8000, color: '#38BDF8' },
    { name: 'Rent', spent: 4000, total: 8000, color: '#64748B' },
    { name: 'Entertainment', spent: 3000, total: 6000, color: '#8B5CF6' },
    { name: 'Other', spent: 7000, total: 9000, color: '#F59E0B' },
  ],
  recommendations: [
    { category: 'Food', title: 'A little less takeaway could add up', body: 'A 15% reduction from an estimated ₹6,200 in monthly food delivery orders could leave about ₹930 more this month.', amount: 930 },
  ],
}

export const navGroups = [
  { label: 'OVERVIEW', items: [{ name: 'Dashboard', path: '/', icon: 'LayoutDashboard' }, { name: 'Transactions', path: '/transactions', icon: 'ArrowLeftRight' }, { name: 'Bank statements', path: '/statements', icon: 'FileSpreadsheet' }, { name: 'Accounts', path: '/accounts', icon: 'Landmark' }] },
  { label: 'FINANCIAL MANAGEMENT', items: [{ name: 'AI insights', path: '/insights', icon: 'Sparkles' }, { name: 'Subscriptions', path: '/subscriptions', icon: 'Repeat2' }, { name: 'Budgets', path: '/budgets', icon: 'ChartNoAxesCombined' }, { name: 'Savings goals', path: '/goals', icon: 'Target' }, { name: 'Bills & reminders', path: '/bills', icon: 'CalendarDays' }] },
  { label: 'ANALYTICS', items: [{ name: 'Reports & analytics', path: '/reports', icon: 'ChartPie' }, { name: 'Spending forecast', path: '/forecast', icon: 'ChartNoAxesCombined' }] },
  { label: 'AI TOOLS', items: [{ name: 'AI financial assistant', path: '/assistant', icon: 'MessageCircle' }, { name: 'Notifications', path: '/notifications', icon: 'Bell' }] },
]

export const routeDetails = {
  '/statements': { title: 'Bank statements', subtitle: 'Bring your financial activity into one clear picture.', icon: 'FileSpreadsheet', description: 'Statement upload, transaction extraction, duplicate review and import history will be available when the backend and document processing phases are connected.' },
  '/accounts': { title: 'Your accounts', subtitle: 'A unified view of the places you keep your money.', icon: 'Landmark', description: 'Multi-account management will connect to your secure financial profile in the next implementation phases.' },
  '/insights': { title: 'AI insights', subtitle: 'Useful patterns, explained with your numbers.', icon: 'Sparkles', description: 'Personalized insights will be calculated from your own transaction history once the analytics service is connected.' },
  '/subscriptions': { title: 'Subscriptions', subtitle: 'Keep recurring costs easy to spot.', icon: 'Repeat2', description: 'Recurring payment detection and subscription management will be connected to transaction history in a later phase.' },
  '/budgets': { title: 'Budgets', subtitle: 'Make room for the things that matter.', icon: 'ChartNoAxesCombined', description: 'Budget creation, category spending and threshold alerts will be backed by your financial data in a later phase.' },
  '/goals': { title: 'Savings goals', subtitle: 'Give your plans a number and a timeline.', icon: 'Target', description: 'Goal tracking and progress calculations will be connected to your accounts and transactions in a later phase.' },
  '/bills': { title: 'Bills & reminders', subtitle: 'Know what is coming up and when.', icon: 'CalendarDays', description: 'Payment reminders and mark-as-paid updates will be connected to your secure profile in a later phase.' },
  '/reports': { title: 'Reports & analytics', subtitle: 'See the bigger picture across your finances.', icon: 'ChartPie', description: 'Exportable monthly, yearly and category reports will use backend-calculated totals in a later phase.' },
  '/forecast': { title: 'Spending forecast', subtitle: 'An estimate based on your own transaction history.', icon: 'ChartNoAxesCombined', description: 'Explore an estimate of upcoming expenses.' },
  '/assistant': { title: 'AI assistant', subtitle: 'Ask thoughtful questions about your money.', icon: 'MessageCircle', description: 'The assistant will use only calculated, user-authorized context from the backend when the AI service is integrated.' },
  '/notifications': { title: 'Notifications', subtitle: 'A calm place to catch up on what needs attention.', icon: 'Bell', description: 'Payment, budget and insight notifications will be populated from your account activity in a later phase.' },
  '/settings': { title: 'Settings', subtitle: 'Make FinSight feel like your own.', icon: 'Settings2', description: 'Theme preference is saved on this device. Account and notification settings will be connected to your profile in a later phase.' },
}

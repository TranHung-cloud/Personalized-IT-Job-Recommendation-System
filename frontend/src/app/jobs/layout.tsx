import { DashboardShell } from "@/components/dashboard/DashboardShell";

export default function JobsLayout({ children }: LayoutProps<"/jobs">) {
  return <DashboardShell variant="user">{children}</DashboardShell>;
}

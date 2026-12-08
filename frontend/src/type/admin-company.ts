export type CompanySummary = {
  id: string;
  name: string;
  hasLogo: boolean;
  jobCount: number;
  userCount: number;
};

export type SimilarCompany = CompanySummary & { similarity: number };
export type AdminCompany = CompanySummary & {
  similarCompanyCount: number;
  similarCompanies: SimilarCompany[];
};

export type CompanyJob = {
  id: string;
  title: string;
  siteName: string | null;
  sourceUrl: string | null;
};

export type CompanyMember = {
  id: string;
  email: string;
  experiences: { position: string; startAt: string; endAt: string | null }[];
};

export type CompanyPage<T> = {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
};

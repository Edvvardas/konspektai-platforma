export type UUID = string;

export interface Me {
  id: UUID;
  email: string;
  displayName: string;
  role: 'STUDENT' | 'ADMIN';
  admin: boolean;
  timezone: string;
}

export interface CatalogItem { id: UUID; name: string; parentId: UUID | null }
export interface CatalogTree {
  universities: CatalogItem[];
  programs: CatalogItem[];
  subjects: CatalogItem[];
  topics: CatalogItem[];
  types: CatalogItem[];
  groups: CatalogItem[];
}
export interface TopicPath {
  topicId: UUID; topicName: string;
  subjectId: UUID; subjectName: string;
  programId: UUID; programName: string;
  universityId: UUID; universityName: string;
}

export interface ResultRow {
  id: UUID; title: string; form: string; formLabel: string; typeName: string; path: TopicPath | null;
  authorName: string; publishedAt: string | null; ratingAvg: number; ratingCount: number;
}
export interface SearchResult { items: ResultRow[]; total: number; page: number; totalPages: number }
export interface MineRow {
  id: UUID; title: string; form: string; formLabel: string; status: string; statusLabel: string;
  updatedAt: string; ratingAvg: number;
}
export interface CommentRow { id: UUID; authorName: string; body: string; createdAt: string; mine: boolean; edited: boolean }
export interface MaterialDetail {
  id: UUID; title: string; description: string | null; form: 'FILE' | 'NOTE' | 'FLASHCARDS'; formLabel: string;
  status: 'DRAFT' | 'PUBLISHED' | 'REMOVED'; statusLabel: string; topicId: UUID | null; typeId: UUID | null;
  path: TopicPath | null; typeName: string; authorName: string; publishedAt: string | null; downloadCount: number;
  ratingAvg: number; ratingCount: number; myScore: number | null; mine: boolean; rightsConfirmed: boolean;
  canAdminRemove?: boolean;
  file: { name: string; size: number; mimeType: string; previewable: boolean; clean: boolean } | null;
  content: { html: string; actionLabel: string | null; actionUrl: string | null } | null;
  comments: CommentRow[];
}

export interface MaterialSummary {
  id: UUID; authorId: UUID; form: string; status: 'DRAFT' | 'PUBLISHED' | 'REMOVED'; title: string;
  description: string | null; topicId: UUID | null; typeId: UUID | null; publishedAt: string | null; updatedAt: string;
}
export interface NoteRow { id: UUID; title: string; status: string; statusLabel: string; mine: boolean; authorName: string; updatedAt: string }
export interface CoAuthor { userId: UUID; name: string; email: string; active: boolean }
export interface NoteEditor {
  note: { material: MaterialSummary; content: string; revision: number; author: boolean; editable: boolean; authorName: string; coauthors: CoAuthor[] };
  statusLabel: string;
  path: TopicPath | null;
}

export interface SetRow { id: UUID; title: string; status: string; statusLabel: string; cardCount: number }
export interface AdminSetRow extends SetRow { authorName: string }
export interface Flashcard { id: UUID; question: string; answer: string; sortOrder: number }
export interface SetResponse {
  set: { material: MaterialSummary; cards: Flashcard[]; sourceNoteId: UUID | null; sourceTitle: string | null };
  statusLabel: string;
  path: TopicPath | null;
}

export interface CalendarEntry {
  id: UUID; title: string; dueAt: string; due: string; date: string; subjectName: string; groupName: string | null;
  group: boolean; cancelled: boolean; mine: boolean; statusLabel: string;
}
export interface CalendarDay { date: string; dayOfMonth: number; inMonth: boolean; today: boolean; entries: CalendarEntry[] }
export interface CalendarView {
  monthLabel: string; month: string; prevMonth: string; nextMonth: string; weeks: CalendarDay[][];
  entries: CalendarEntry[]; groups: CatalogItem[]; subjects: CatalogItem[];
}
export interface Reminder { enabled: boolean; minutesBefore: number; email: boolean; platform: boolean; override?: boolean }
export interface AssessmentDetail {
  id: UUID; title: string; subjectId: UUID; subjectName: string; groupId: UUID | null; groupName: string | null;
  group: boolean; cancelled: boolean; dueAt: string; due: string; dueInput: string; authorName: string;
  canEdit: boolean; statusLabel: string; reminder: Reminder; groups: CatalogItem[]; subjects: CatalogItem[];
}

export interface GroupRow { id: UUID; name: string; programName: string; member: boolean }
export interface NotificationView { id: UUID; message: string; link: string | null; createdAt: string; read: boolean }
export interface EmailRow { recipient: string; subject: string; body: string; link: string | null; createdAt: string }
export interface Profile {
  email: string; displayName: string; timezone: string; programId: UUID | null; programName: string; role: string;
  timezones: string[]; groups: CatalogItem[];
}
export interface UserRow { id: UUID; email: string; displayName: string; role: string; status: string; createdAt: string }
export interface ReportView {
  id: UUID; targetType: string; targetTitle: string; targetPreview: string | null; targetLink: string | null;
  reason: string; reasonLabel: string; explanation: string | null; status: string; decision: string | null;
  decisionLabel: string | null; decisionReason: string | null; reporterName: string; reviewerName: string | null;
  createdAt: string; reviewedAt: string | null;
}
export interface AuditRecord { id: UUID; actorEmail: string; action: string; objectType: string; objectId: UUID | null; reason: string | null; createdAt: string }

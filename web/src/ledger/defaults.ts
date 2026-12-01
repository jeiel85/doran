import type { Category } from "./model";

/** 폰의 model/Defaults.kt와 같은 기본 카테고리. id가 고정이라 폰이 고친 것이 오면 그것이 이깁니다. */
const c = (id: string, name: string, kind: "e" | "i", icon: string, color: number, order: number): Category =>
  ({ id, name, kind, icon, color, order, hidden: false, parentId: null });

export const DEFAULT_CATEGORIES: Category[] = [
  c("c.food", "식비", "e", "food", 0, 0),
  c("c.cafe", "카페·간식", "e", "cafe", 1, 1),
  c("c.drinks", "술·유흥", "e", "drinks", 2, 2),
  c("c.household", "생활용품", "e", "household", 3, 3),
  c("c.shopping", "쇼핑", "e", "shopping", 4, 4),
  c("c.beauty", "의류·미용", "e", "beauty", 5, 5),
  c("c.transit", "교통", "e", "transit", 6, 6),
  c("c.car", "자동차", "e", "car", 7, 7),
  c("c.housing", "주거·관리비", "e", "housing", 8, 8),
  c("c.telecom", "통신", "e", "telecom", 9, 9),
  c("c.medical", "의료·건강", "e", "medical", 10, 10),
  c("c.education", "교육", "e", "education", 11, 11),
  c("c.childcare", "육아", "e", "childcare", 0, 12),
  c("c.pets", "반려동물", "e", "pets", 1, 13),
  c("c.leisure", "문화·여가", "e", "leisure", 2, 14),
  c("c.travel", "여행", "e", "travel", 3, 15),
  c("c.gift", "경조사·선물", "e", "gift", 4, 16),
  c("c.insurance", "보험", "e", "insurance", 5, 17),
  c("c.tax", "세금·공과금", "e", "tax", 6, 18),
  c("c.subscription", "구독", "e", "subscription", 7, 19),
  c("c.allowance", "용돈", "e", "allowance", 8, 20),
  c("c.etc", "기타", "e", "etc", 9, 21),
  c("c.salary", "급여", "i", "salary", 0, 0),
  c("c.side", "부수입", "i", "side", 1, 1),
  c("c.interest", "금융수입", "i", "interest", 2, 2),
  c("c.income_etc", "기타수입", "i", "income_etc", 3, 3),
];

export const EXPENSE_FALLBACK = "c.etc";
export const INCOME_FALLBACK = "c.income_etc";
export const ALLOWANCE = "c.allowance";

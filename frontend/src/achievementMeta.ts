export const badgeEmoji: Record<string, string> = {
  FIRST_POMODORO: '🍅',
  STREAK_3: '🔥',
  STREAK_7: '📅',
  STREAK_30: '🏆',
  DAILY_8: '⚡',
  TOTAL_50: '🌱',
  TOTAL_200: '👑',
  EARLY_BIRD: '🌅',
  FIRST_AI_PLAN: '✨',
  FIRST_STUDY_MESSAGE: '💬'
};

export function badgeEmojiFor(code: string) {
  return badgeEmoji[code] ?? '🍅';
}

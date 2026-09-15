import { request } from './api';

export interface StudyMessage { id: number; senderId: number; senderName: string; content: string; messageType: 'TEXT' | 'EMOJI'; createdAt: string; conversationId: number | null }
export interface StudyUser { id: number; nickname: string; username: string }
export interface Conversation { id: number; peerId: number; peerName: string }
export const studyApi = {
  room: () => request<{ id: number; name: string; memberCount: number }>('/api/study/room'),
  online: () => request<StudyUser[]>('/api/study/online'),
  conversations: () => request<Conversation[]>('/api/study/conversations'),
  open: (userId: number) => request<Conversation>('/api/study/conversations', { method: 'POST', body: JSON.stringify({ userId }) }),
  history: (conversationId: number | null) => request<StudyMessage[]>(conversationId === null ? '/api/study/messages' : `/api/study/conversations/${conversationId}/messages`),
  send: (conversationId: number | null, content: string, messageType: 'TEXT' | 'EMOJI') => request<StudyMessage>(conversationId === null ? '/api/study/messages' : `/api/study/conversations/${conversationId}/messages`, { method: 'POST', body: JSON.stringify({ content, messageType }) })
};

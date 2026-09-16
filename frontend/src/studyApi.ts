import { request } from './api';

export interface StudyRoomInfo { id: number; roomKey: string; name: string; memberCount: number }
export interface StudyRoomSummary extends StudyRoomInfo {
  joined: boolean;
  disabled: boolean;
  manageable: boolean;
}
export interface StudyMessage { id: number; senderId: number; senderName: string; content: string; messageType: 'TEXT' | 'EMOJI'; createdAt: string; conversationId: number | null }
export interface StudyUser { id: number; nickname: string; username: string }
export interface Conversation { id: number; peerId: number; peerName: string }
export const studyApi = {
  room: () => request<StudyRoomInfo>('/api/study/room'),
  rooms: () => request<StudyRoomSummary[]>('/api/study/rooms'),
  createRoom: (name: string) => request<StudyRoomSummary>('/api/study/rooms', { method: 'POST', body: JSON.stringify({ name }) }),
  joinRoom: (roomId: number) => request<StudyRoomSummary>(`/api/study/rooms/${roomId}/join`, { method: 'POST' }),
  leaveRoom: (roomId: number) => request<StudyRoomSummary>(`/api/study/rooms/${roomId}/join`, { method: 'DELETE' }),
  disableRoom: (roomId: number) => request<StudyRoomSummary>(`/api/study/rooms/${roomId}/disable`, { method: 'POST' }),
  enableRoom: (roomId: number) => request<StudyRoomSummary>(`/api/study/rooms/${roomId}/enable`, { method: 'POST' }),
  deleteRoom: (roomId: number) => request<void>(`/api/study/rooms/${roomId}`, { method: 'DELETE' }),
  online: (roomId: number | null = null) => request<StudyUser[]>(roomId === null ? '/api/study/online' : `/api/study/rooms/${roomId}/online`),
  roomHistory: (roomId: number | null) => request<StudyMessage[]>(roomId === null ? '/api/study/messages' : `/api/study/rooms/${roomId}/messages`),
  roomSend: (roomId: number | null, content: string, messageType: 'TEXT' | 'EMOJI') => request<StudyMessage>(roomId === null ? '/api/study/messages' : `/api/study/rooms/${roomId}/messages`, { method: 'POST', body: JSON.stringify({ content, messageType }) }),
  conversations: () => request<Conversation[]>('/api/study/conversations'),
  open: (userId: number) => request<Conversation>('/api/study/conversations', { method: 'POST', body: JSON.stringify({ userId }) }),
  privateHistory: (conversationId: number) => request<StudyMessage[]>(`/api/study/conversations/${conversationId}/messages`),
  privateSend: (conversationId: number, content: string, messageType: 'TEXT' | 'EMOJI') => request<StudyMessage>(`/api/study/conversations/${conversationId}/messages`, { method: 'POST', body: JSON.stringify({ content, messageType }) }),
  history: (conversationId: number | null) => conversationId === null ? request<StudyMessage[]>('/api/study/messages') : request<StudyMessage[]>(`/api/study/conversations/${conversationId}/messages`),
  send: (conversationId: number | null, content: string, messageType: 'TEXT' | 'EMOJI') => conversationId === null
    ? request<StudyMessage>('/api/study/messages', { method: 'POST', body: JSON.stringify({ content, messageType }) })
    : request<StudyMessage>(`/api/study/conversations/${conversationId}/messages`, { method: 'POST', body: JSON.stringify({ content, messageType }) })
};

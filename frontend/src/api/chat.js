import api from './axios';

export const getRooms = () => api.get('/rooms');
export const createRoom = (data) => api.post('/rooms', data);
// 초대 코드로 참가 (방 id만으로는 참가할 수 없다)
export const joinRoom = (inviteCode) => api.post('/rooms/join', { inviteCode });
export const regenerateInviteCode = (roomId) => api.post(`/rooms/${roomId}/invite-code`);
export const getMembers = (roomId) => api.get(`/rooms/${roomId}/members`);
export const getMessages = (roomId, cursor, size = 20) =>
    api.get(`/rooms/${roomId}/messages`, { params: { cursor, size } });
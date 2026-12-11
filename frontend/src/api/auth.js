import api from './axios';

export const signup = (data) => api.post('/auth/signup', data);
export const login = (data) => api.post('/auth/login', data);
// 서버의 Refresh Token 폐기. 실패해도 로컬 로그아웃은 진행한다.
export const logout = (refreshToken) =>
    api.post('/auth/logout', null, { headers: { Authorization: `Bearer ${refreshToken}` } });
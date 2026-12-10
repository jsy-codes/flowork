import axios from 'axios';

// 기본값은 같은 출처의 /api — 운영은 nginx가, 로컬 개발은 Vite dev server가 백엔드로 프록시한다.
// 백엔드를 다른 주소에 두는 경우에만 VITE_API_URL로 덮어쓴다.
export const API_BASE_URL = import.meta.env.VITE_API_URL || '/api';

const api = axios.create({
    baseURL: API_BASE_URL,
});
// 요청마다 토큰 자동 첨부
api.interceptors.request.use((config) => {
    const token = localStorage.getItem('accessToken');
    if (token) config.headers.Authorization = `Bearer ${token}`;
    return config;
});

// 401 시 refresh 재시도
api.interceptors.response.use(
    (response) => response,
    async (error) => {
        const original = error.config;
        if (error.response?.status === 401 && !original._retry) {
            original._retry = true;
            try {
                const refreshToken = localStorage.getItem('refreshToken');
                const { data } = await axios.post(`${API_BASE_URL}/auth/refresh`, null, {
                    headers: { Authorization: `Bearer ${refreshToken}` },
                });
                localStorage.setItem('accessToken', data.accessToken);
                localStorage.setItem('refreshToken', data.refreshToken);
                original.headers.Authorization = `Bearer ${data.accessToken}`;
                return api(original);
            } catch {
                localStorage.clear();
                window.location.href = '/login';
            }
        }
        return Promise.reject(error);
    }
);

export default api;
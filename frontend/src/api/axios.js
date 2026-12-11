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

// 동시에 여러 요청이 401을 받아도 refresh는 한 번만 보낸다.
// Refresh Token은 한 번 쓰면 폐기(회전)되므로, 같은 토큰으로 두 번 요청하면 서버가 재사용으로 보고 전부 폐기한다.
let refreshPromise = null;

const refreshTokens = () => {
    if (!refreshPromise) {
        const refreshToken = localStorage.getItem('refreshToken');
        refreshPromise = axios
            .post(`${API_BASE_URL}/auth/refresh`, null, {
                headers: { Authorization: `Bearer ${refreshToken}` },
            })
            .then(({ data }) => {
                localStorage.setItem('accessToken', data.accessToken);
                localStorage.setItem('refreshToken', data.refreshToken);
                return data.accessToken;
            })
            .finally(() => {
                refreshPromise = null;
            });
    }
    return refreshPromise;
};

// 401 시 refresh 후 원래 요청 재시도
api.interceptors.response.use(
    (response) => response,
    async (error) => {
        const original = error.config;
        const isAuthCall = original?.url?.startsWith('/auth/');
        if (error.response?.status === 401 && !original._retry && !isAuthCall) {
            original._retry = true;
            try {
                const accessToken = await refreshTokens();
                original.headers.Authorization = `Bearer ${accessToken}`;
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

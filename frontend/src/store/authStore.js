import { create } from 'zustand';
import { logout as logoutApi } from '../api/auth';

const useAuthStore = create((set) => ({
    user: null,
    accessToken: localStorage.getItem('accessToken') || null,

    login: (accessToken, refreshToken, user) => {
        localStorage.setItem('accessToken', accessToken);
        localStorage.setItem('refreshToken', refreshToken);
        set({ accessToken, user });
    },

    logout: () => {
        const refreshToken = localStorage.getItem('refreshToken');
        if (refreshToken) logoutApi(refreshToken).catch(() => {});
        localStorage.clear();
        set({ user: null, accessToken: null });
    },
}));

export default useAuthStore;
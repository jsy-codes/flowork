import { useEffect, useState } from 'react';
import { getRoomTasks, createTask, updateTaskStatus } from '../../api/task';
import { getMembers } from '../../api/chat';

const STATUS = {
    PENDING: { label: '대기 중', color: '#f6ad55' },
    IN_PROGRESS: { label: '진행 중', color: '#4299e1' },
    COMPLETED: { label: '완료', color: '#48bb78' },
};

function TaskPanel({ roomId }) {
    const [tasks, setTasks] = useState([]);
    const [members, setMembers] = useState([]);
    const [showCreate, setShowCreate] = useState(false);
    const [form, setForm] = useState({ title: '', assigneeId: '' });

    useEffect(() => {
        if (!roomId) return;
        getRoomTasks(roomId).then(({ data }) => setTasks(data));
        getMembers(roomId).then(({ data }) => setMembers(data));
    }, [roomId]);

    const handleCreate = async () => {
        if (!form.title.trim() || !form.assigneeId) return;
        try {
            const { data } = await createTask({
                title: form.title,
                roomId,
                assigneeId: Number(form.assigneeId),
            });
            setTasks((prev) => [...prev, data]);
            setForm({ title: '', assigneeId: '' });
            setShowCreate(false);
        } catch {
            alert('Task 생성에 실패했습니다.');
        }
    };

    const handleStatusChange = async (taskId, status) => {
        try {
            const { data } = await updateTaskStatus(taskId, status);
            setTasks((prev) => prev.map((t) => (t.id === taskId ? data : t)));
        } catch {
            alert('상태 변경에 실패했습니다.');
        }
    };

    return (
        <div style={styles.container}>
            <div style={styles.header}>
                <span style={styles.title}>Task</span>
                <button style={styles.addBtn} onClick={() => setShowCreate(!showCreate)}>+ 추가</button>
            </div>

            {showCreate && (
                <div style={styles.createBox}>
                    <input
                        style={styles.input}
                        placeholder="Task 제목"
                        value={form.title}
                        onChange={(e) => setForm({ ...form, title: e.target.value })}
                    />
                    <select
                        style={styles.input}
                        value={form.assigneeId}
                        onChange={(e) => setForm({ ...form, assigneeId: e.target.value })}
                    >
                        <option value="">담당자 선택</option>
                        {members.map((m) => (
                            <option key={m.id} value={m.id}>{m.username}</option>
                        ))}
                    </select>
                    <button style={styles.createBtn} onClick={handleCreate}>생성</button>
                </div>
            )}

            {Object.entries(STATUS).map(([status, { label, color }]) => {
                const items = tasks.filter((t) => t.status === status);
                return (
                    <div key={status} style={styles.group}>
                        <div style={{ ...styles.groupLabel, color }}>{label} ({items.length})</div>
                        {items.map((task) => (
                            <div key={task.id} style={styles.taskItem}>
                                <span style={styles.taskTitle}>{task.title}</span>
                                <span style={styles.assignee}>@{task.assigneeUsername}</span>
                                <select
                                    style={styles.select}
                                    value={task.status}
                                    onChange={(e) => handleStatusChange(task.id, e.target.value)}
                                >
                                    {Object.entries(STATUS).map(([value, { label: l }]) => (
                                        <option key={value} value={value}>{l}</option>
                                    ))}
                                </select>
                            </div>
                        ))}
                    </div>
                );
            })}
        </div>
    );
}

const styles = {
    container: { width: '280px', borderLeft: '1px solid #eee', height: '100vh', overflowY: 'auto', padding: '16px' },
    header: { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' },
    title: { fontWeight: 'bold', fontSize: '15px' },
    addBtn: { background: '#4f46e5', color: '#fff', border: 'none', borderRadius: '6px', padding: '6px 12px', cursor: 'pointer', fontSize: '12px' },
    createBox: { background: '#f9f9f9', borderRadius: '8px', padding: '12px', marginBottom: '16px' },
    input: { display: 'block', width: '100%', padding: '8px', marginBottom: '8px', borderRadius: '6px', border: '1px solid #ddd', fontSize: '13px', boxSizing: 'border-box' },
    createBtn: { width: '100%', padding: '8px', background: '#4f46e5', color: '#fff', border: 'none', borderRadius: '6px', cursor: 'pointer', fontSize: '13px' },
    group: { marginBottom: '16px' },
    groupLabel: { fontWeight: 'bold', fontSize: '12px', marginBottom: '8px' },
    taskItem: { background: '#f9f9f9', borderRadius: '8px', padding: '10px', marginBottom: '6px' },
    taskTitle: { display: 'block', fontSize: '13px', fontWeight: '500', marginBottom: '4px' },
    assignee: { fontSize: '11px', color: '#888' },
    select: { display: 'block', width: '100%', marginTop: '6px', padding: '4px', borderRadius: '4px', border: '1px solid #ddd', fontSize: '12px' },
};

export default TaskPanel;
import { useEffect, useState } from 'react';
import { getRooms, createRoom, joinRoom } from '../../api/chat';
import useChatStore from '../../store/chatStore';

function ChatRoomList({ onSelectRoom }) {
    const { rooms, setRooms, currentRoom } = useChatStore();
    const [showCreate, setShowCreate] = useState(false);
    const [roomName, setRoomName] = useState('');
    const [showJoin, setShowJoin] = useState(false);
    const [inviteCode, setInviteCode] = useState('');
    const [joinError, setJoinError] = useState('');

    useEffect(() => {
        getRooms().then(({ data }) => setRooms(data));
    }, []);

    const handleCreate = async () => {
        if (!roomName.trim()) return;
        const { data } = await createRoom({ name: roomName, type: 'GROUP' });
        setRooms([...rooms, data]);
        setRoomName('');
        setShowCreate(false);
    };

    const handleJoin = async () => {
        if (!inviteCode.trim()) return;
        try {
            const { data } = await joinRoom(inviteCode.trim());
            setRooms([...rooms, data]);
            setInviteCode('');
            setJoinError('');
            setShowJoin(false);
            onSelectRoom(data);
        } catch (err) {
            setJoinError(err.response?.data?.message || '참가에 실패했습니다.');
        }
    };

    return (
        <div style={styles.container}>
            <div style={styles.header}>
                <span style={styles.headerTitle}>채팅방</span>
                <div>
                    <button style={styles.joinBtn} onClick={() => setShowJoin(!showJoin)} title="초대 코드로 참가">코드</button>
                    <button style={styles.addBtn} onClick={() => setShowCreate(!showCreate)} title="채팅방 만들기">+</button>
                </div>
            </div>

            {showCreate && (
                <div style={styles.createBox}>
                    <input
                        style={styles.input}
                        placeholder="채팅방 이름"
                        value={roomName}
                        onChange={(e) => setRoomName(e.target.value)}
                    />
                    <button style={styles.createBtn} onClick={handleCreate}>생성</button>
                </div>
            )}

            {showJoin && (
                <div style={styles.createBox}>
                    <input
                        style={styles.input}
                        placeholder="초대 코드"
                        value={inviteCode}
                        onChange={(e) => setInviteCode(e.target.value)}
                    />
                    {joinError && <p style={styles.error}>{joinError}</p>}
                    <button style={styles.createBtn} onClick={handleJoin}>참가</button>
                </div>
            )}

            {rooms.map((room) => (
                <div
                    key={room.id}
                    style={{ ...styles.roomItem, background: currentRoom?.id === room.id ? '#e8e8ff' : 'transparent' }}
                    onClick={() => onSelectRoom(room)}
                >
                    # {room.name}
                </div>
            ))}
        </div>
    );
}

const styles = {
    container: { width: '220px', background: '#1a1a2e', color: '#fff', height: '100vh', display: 'flex', flexDirection: 'column' },
    header: { display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '20px 16px 12px' },
    headerTitle: { fontWeight: 'bold', fontSize: '15px' },
    joinBtn: { background: 'none', border: '1px solid #555', color: '#ccc', fontSize: '11px', cursor: 'pointer', borderRadius: '4px', padding: '2px 6px', marginRight: '6px' },
    error: { color: '#f87171', fontSize: '12px', margin: '0 0 6px' },
    addBtn: { background: 'none', border: 'none', color: '#fff', fontSize: '20px', cursor: 'pointer' },
    createBox: { padding: '0 12px 12px' },
    input: { width: '100%', padding: '8px', borderRadius: '6px', border: 'none', fontSize: '13px', boxSizing: 'border-box', marginBottom: '6px' },
    createBtn: { width: '100%', padding: '8px', background: '#4f46e5', color: '#fff', border: 'none', borderRadius: '6px', cursor: 'pointer', fontSize: '13px' },
    roomItem: { padding: '10px 16px', cursor: 'pointer', fontSize: '14px', borderRadius: '6px', margin: '2px 8px' },
};

export default ChatRoomList;
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { api, getErrorMessage, loadStoredToken } from '../api/client';
import { useAuth } from '../context/AuthContext';
import './Chat.css';

function resolveChatSockUrl() {
  const base = import.meta.env.VITE_API_URL ?? '';
  if (!base) {
    return `${window.location.protocol}//${window.location.host}/chat`;
  }
  return `${String(base).replace(/\/$/, '')}/chat`;
}

function formatTime(iso) {
  if (!iso) return '';
  try {
    return new Date(iso).toLocaleString();
  } catch {
    return String(iso);
  }
}

function mergeById(existing, incoming) {
  const map = new Map();
  for (const m of existing) map.set(m.id, m);
  for (const m of incoming) map.set(m.id, m);
  return Array.from(map.values()).sort((a, b) => String(a.timestamp).localeCompare(String(b.timestamp)));
}

export default function Chat() {
  const { user } = useAuth();
  const [connected, setConnected] = useState(false);
  const [connectError, setConnectError] = useState(null);
  const [mode, setMode] = useState('group');
  const [directory, setDirectory] = useState([]);
  const [onlineEmails, setOnlineEmails] = useState(() => new Set());
  const [dmPeer, setDmPeer] = useState(null);
  const [groupMessages, setGroupMessages] = useState([]);
  const [directMessages, setDirectMessages] = useState([]);
  const [draft, setDraft] = useState('');

  const clientRef = useRef(null);

  const myEmail = user?.email ?? null;

  const visibleMessages = useMemo(() => {
    if (mode === 'group') {
      return groupMessages.filter((m) => m.channel === 'GROUP');
    }
    if (!dmPeer || !myEmail) return [];
    return directMessages
      .filter(
        (m) =>
          m.channel === 'DIRECT' &&
          ((m.senderEmail === myEmail && m.recipientEmail === dmPeer) ||
            (m.senderEmail === dmPeer && m.recipientEmail === myEmail)),
      )
      .sort((a, b) => String(a.timestamp).localeCompare(String(b.timestamp)));
  }, [mode, groupMessages, directMessages, dmPeer, myEmail]);

  const bootstrapRest = useCallback(async () => {
    const [usersRes, presenceRes, recentRes] = await Promise.all([
      api.get('/api/chat/users'),
      api.get('/api/chat/presence'),
      api.get('/api/chat/messages/recent?limit=120'),
    ]);
    setDirectory(usersRes.data ?? []);
    const online = new Set(presenceRes.data?.onlineEmails ?? []);
    setOnlineEmails(online);
    const recent = recentRes.data ?? [];
    setGroupMessages((prev) => mergeById(prev, recent));
  }, []);

  useEffect(() => {
    if (!user) return undefined;
    let cancelled = false;
    (async () => {
      try {
        await bootstrapRest();
      } catch (e) {
        if (!cancelled) setConnectError(getErrorMessage(e));
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [user, bootstrapRest]);

  useEffect(() => {
    if (!user) return undefined;

    const token = loadStoredToken();
    if (!token) return undefined;

    setConnectError(null);
    setConnected(false);

    const client = new Client({
      webSocketFactory: () => new SockJS(resolveChatSockUrl()),
      reconnectDelay: 4000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      connectHeaders: {
        Authorization: `Bearer ${token}`,
      },
      onConnect: () => {
        setConnected(true);
        setConnectError(null);

        client.subscribe('/topic/messages', (msg) => {
          try {
            const body = JSON.parse(msg.body);
            setGroupMessages((prev) => mergeById(prev, [body]));
          } catch {
            /* ignore */
          }
        });

        client.subscribe('/user/queue/private', (msg) => {
          try {
            const body = JSON.parse(msg.body);
            setDirectMessages((prev) => mergeById(prev, [body]));
          } catch {
            /* ignore */
          }
        });

        client.subscribe('/topic/presence', (msg) => {
          try {
            const body = JSON.parse(msg.body);
            setOnlineEmails(new Set(body.onlineEmails ?? []));
          } catch {
            /* ignore */
          }
        });

        bootstrapRest().catch(() => {});
      },
      onDisconnect: () => setConnected(false),
      onWebSocketClose: () => setConnected(false),
      onStompError: (frame) => {
        const message = frame?.headers?.message || 'STOMP error';
        setConnectError(message);
      },
      onWebSocketError: () => setConnectError('WebSocket transport error'),
    });

    clientRef.current = client;
    client.activate();

    return () => {
      try {
        client.deactivate();
      } catch {
        /* ignore */
      }
      clientRef.current = null;
    };
  }, [user?.email, user, bootstrapRest]);

  const send = async () => {
    const trimmed = draft.trim();
    if (!trimmed || !connected) return;
    const client = clientRef.current;
    if (!client?.connected) return;

    try {
      if (mode === 'group') {
        client.publish({
          destination: '/app/chat.send',
          body: JSON.stringify({ content: trimmed, recipientEmail: null }),
        });
      } else {
        if (!dmPeer) {
          setConnectError('Pick someone to DM');
          return;
        }
        client.publish({
          destination: '/app/chat.send',
          body: JSON.stringify({ content: trimmed, recipientEmail: dmPeer }),
        });
      }
      setDraft('');
      setConnectError(null);
    } catch (e) {
      setConnectError(e?.message ?? 'Send failed');
    }
  };

  useEffect(() => {
    if (mode === 'direct' && !dmPeer && directory.length > 0) {
      setDmPeer(directory[0].email);
    }
  }, [mode, dmPeer, directory]);

  return (
    <div className="chat-shell">
      <h1 className="page-title">Chat</h1>
      <p className="muted" style={{ marginTop: '-0.5rem', marginBottom: '1.25rem' }}>
        STOMP over SockJS on <code>/chat</code> · group messages on <code>/topic/messages</code>
      </p>

      <div className="chat-grid">
        <aside className="chat-sidebar">
          <div className="chat-mode">
            <button
              type="button"
              className={`btn ${mode === 'group' ? '' : 'btn-ghost'}`}
              onClick={() => setMode('group')}
            >
              Group
            </button>
            <button
              type="button"
              className={`btn ${mode === 'direct' ? '' : 'btn-ghost'}`}
              onClick={() => setMode('direct')}
            >
              Direct
            </button>
          </div>

          {mode === 'direct' && (
            <div className="chat-peer-select">
              <label htmlFor="chat-peer">Message</label>
              <select
                id="chat-peer"
                className="chat-select"
                value={dmPeer ?? ''}
                onChange={(e) => setDmPeer(e.target.value || null)}
              >
                <option value="" disabled>
                  Select a contact
                </option>
                {directory.map((u) => (
                  <option key={u.email} value={u.email}>
                    {u.name} ({u.email})
                  </option>
                ))}
              </select>
            </div>
          )}

          <div>
            <div className="muted" style={{ fontSize: '0.8rem', marginBottom: '0.5rem' }}>
              Directory ({directory.length})
            </div>
            <ul className="chat-peer-list">
              {directory.map((u) => {
                const online = onlineEmails.has(u.email);
                return (
                  <li key={u.email} style={{ marginBottom: '0.35rem' }}>
                    <button
                      type="button"
                      className={`btn btn-ghost btn-sm ${mode === 'direct' && dmPeer === u.email ? 'nav-cta' : ''}`}
                      onClick={() => {
                        setMode('direct');
                        setDmPeer(u.email);
                      }}
                    >
                      <span className={`chat-peer-dot ${online ? 'online' : 'offline'}`} />
                      <span style={{ fontWeight: 600 }}>{u.name}</span>
                      <span className="muted" style={{ fontSize: '0.78rem', marginLeft: '0.35rem' }}>
                        {online ? 'online' : 'offline'}
                      </span>
                    </button>
                  </li>
                );
              })}
            </ul>
          </div>
        </aside>

        <section className="chat-main">
          <div className="chat-meta">
            <div>
              <div style={{ fontWeight: 700 }}>
                {mode === 'group' ? 'Group room' : dmPeer ? `DM · ${dmPeer}` : 'Direct messages'}
              </div>
              <div className="muted" style={{ fontSize: '0.82rem', marginTop: '0.15rem' }}>
                Signed in as {user?.name} ({user?.email})
              </div>
            </div>
            <div className={`chat-status ${connected ? 'connected' : 'connecting'}`}>
              {connected ? 'Connected' : 'Connecting…'}
            </div>
          </div>

          {connectError && (
            <div style={{ padding: '0.75rem 1rem', color: '#ff8b7a', fontSize: '0.9rem' }}>{connectError}</div>
          )}

          <div className="chat-log" aria-live="polite">
            {visibleMessages.length === 0 ? (
              <div className="muted">No messages yet. Say hello.</div>
            ) : (
              visibleMessages.map((m) => {
                const mine = myEmail && m.senderEmail === myEmail;
                return (
                  <div key={m.id} className={`chat-bubble ${mine ? 'me' : ''}`}>
                    <div className="chat-bubble-top">
                      <div className="chat-bubble-sender">{m.senderName}</div>
                      <div className="chat-bubble-time">{formatTime(m.timestamp)}</div>
                    </div>
                    <div>{m.content}</div>
                    {m.channel === 'DIRECT' && (
                      <div className="chat-bubble-target">
                        to {mine ? m.recipientEmail : m.senderEmail}
                      </div>
                    )}
                  </div>
                );
              })
            )}
          </div>

          <form
            className="chat-compose"
            onSubmit={(e) => {
              e.preventDefault();
              void send();
            }}
          >
            <input
              type="text"
              value={draft}
              placeholder={mode === 'group' ? 'Message everyone…' : 'Message privately…'}
              onChange={(e) => setDraft(e.target.value)}
              autoComplete="off"
              disabled={!connected}
            />
            <button type="submit" className="btn" disabled={!connected}>
              Send
            </button>
          </form>
        </section>
      </div>
    </div>
  );
}

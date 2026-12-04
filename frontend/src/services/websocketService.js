import { Client } from '@stomp/stompjs';

const RAW_WS_BASE_URL = import.meta.env.VITE_WS_BASE_URL || 'http://localhost:8080/ws';

/**
 * Resolves HTTP/HTTPS/relative WS URLs into native WebSocket (ws:// or wss://) URLs
 * so STOMP runs over a single sticky WebSocket upgrade without SockJS XHR handshake issues
 * on serverless platforms like Vercel Container Runtime.
 */
const resolveNativeWsUrl = (rawUrl) => {
  if (!rawUrl) return 'ws://localhost:8080/ws';
  if (rawUrl.startsWith('ws://') || rawUrl.startsWith('wss://')) {
    return rawUrl;
  }
  if (rawUrl.startsWith('https://')) {
    return 'wss://' + rawUrl.slice('https://'.length);
  }
  if (rawUrl.startsWith('http://')) {
    return 'ws://' + rawUrl.slice('http://'.length);
  }
  if (rawUrl.startsWith('/')) {
    const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    return `${proto}//${window.location.host}${rawUrl}`;
  }
  return rawUrl;
};

class WebSocketService {
  constructor() {
    this.client = null;
    this.activeSubscriptions = new Map();
    this.isConnected = false;
  }

  connect(token, onConnected, onError) {
    if (this.client && this.client.active) {
      if (this.client.connected && onConnected) onConnected();
      return;
    }

    const brokerURL = resolveNativeWsUrl(RAW_WS_BASE_URL);

    this.client = new Client({
      brokerURL,
      connectHeaders: {
        Authorization: `Bearer ${token}`,
      },
      debug: () => {},
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
    });

    this.client.onConnect = () => {
      this.isConnected = true;
      if (onConnected) onConnected();
    };

    this.client.onStompError = (frame) => {
      this.isConnected = false;
      console.error('STOMP Error:', frame.headers['message'], frame.body);
      if (onError) onError(frame);
    };

    this.client.onWebSocketClose = () => {
      this.isConnected = false;
      if (onError) onError();
    };

    this.client.onWebSocketError = () => {
      this.isConnected = false;
      if (onError) onError();
    };

    this.client.activate();
  }

  subscribeToConversation(conversationId, onMessageReceived) {
    if (!this.client || !this.client.connected || !this.isConnected) {
      return null;
    }

    const topic = `/topic/conversation.${conversationId}`;

    if (this.activeSubscriptions.has(topic)) {
      this.activeSubscriptions.get(topic).unsubscribe();
      this.activeSubscriptions.delete(topic);
    }

    const subscription = this.client.subscribe(topic, (message) => {
      if (message.body) {
        try {
          const payload = JSON.parse(message.body);
          onMessageReceived(payload);
        } catch (e) {
          console.error('Failed to parse STOMP message payload:', e);
        }
      }
    });

    this.activeSubscriptions.set(topic, subscription);
    return subscription;
  }

  subscribeToPresence(onPresenceReceived) {
    if (!this.client || !this.client.connected || !this.isConnected) return null;
    const topic = `/topic/presence`;

    if (this.activeSubscriptions.has(topic)) {
      this.activeSubscriptions.get(topic).unsubscribe();
      this.activeSubscriptions.delete(topic);
    }

    const subscription = this.client.subscribe(topic, (message) => {
      if (message.body) {
        try {
          const payload = JSON.parse(message.body);
          onPresenceReceived(payload);
        } catch (e) {
          console.error('Failed to parse presence event:', e);
        }
      }
    });

    this.activeSubscriptions.set(topic, subscription);
    return subscription;
  }

  subscribeToTyping(conversationId, onTypingReceived) {
    if (!this.client || !this.client.connected || !this.isConnected) return null;
    const topic = `/topic/conversation.${conversationId}.typing`;

    if (this.activeSubscriptions.has(topic)) {
      this.activeSubscriptions.get(topic).unsubscribe();
      this.activeSubscriptions.delete(topic);
    }

    const subscription = this.client.subscribe(topic, (message) => {
      if (message.body) {
        try {
          const payload = JSON.parse(message.body);
          onTypingReceived(payload);
        } catch (e) {
          console.error('Failed to parse typing event:', e);
        }
      }
    });

    this.activeSubscriptions.set(topic, subscription);
    return subscription;
  }

  subscribeToUserNotifications(userId, onNotificationReceived) {
    if (!this.client || !this.client.connected || !this.isConnected || !userId) return null;
    const topic = `/topic/user.${userId}.notifications`;

    if (this.activeSubscriptions.has(topic)) {
      this.activeSubscriptions.get(topic).unsubscribe();
      this.activeSubscriptions.delete(topic);
    }

    const subscription = this.client.subscribe(topic, (message) => {
      if (message.body) {
        try {
          const payload = JSON.parse(message.body);
          onNotificationReceived(payload);
        } catch (e) {
          console.error('Failed to parse user notification:', e);
        }
      }
    });

    this.activeSubscriptions.set(topic, subscription);
    return subscription;
  }

  sendTypingIndicator(conversationId, isTyping) {
    if (!this.client || !this.client.connected || !this.isConnected) return false;

    try {
      this.client.publish({
        destination: '/app/chat.typing',
        body: JSON.stringify({
          conversationId,
          typing: isTyping,
        }),
      });
      return true;
    } catch (e) {
      return false;
    }
  }

  sendMessage(conversationId, content, ciphertext = null, iv = null, signature = null) {
    if (!this.client || !this.client.connected || !this.isConnected) {
      return false;
    }

    try {
      this.client.publish({
        destination: '/app/chat.sendMessage',
        body: JSON.stringify({
          conversationId,
          content,
          ciphertext,
          iv,
          signature,
        }),
      });
      return true;
    } catch (e) {
      console.warn('STOMP publish failed, will use REST fallback:', e);
      return false;
    }
  }

  disconnect() {
    if (this.client) {
      this.activeSubscriptions.forEach((sub) => {
        try {
          sub.unsubscribe();
        } catch (e) {
          // ignore cleanup errors
        }
      });
      this.activeSubscriptions.clear();
      try {
        this.client.deactivate();
      } catch (e) {
        // ignore deactivate errors
      }
      this.isConnected = false;
      this.client = null;
    }
  }
}

export const websocketService = new WebSocketService();

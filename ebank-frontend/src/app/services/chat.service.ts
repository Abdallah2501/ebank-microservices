import { Injectable, inject } from '@angular/core';
import { AuthService } from './auth.service';
import { Observable } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class ChatService {
  private auth = inject(AuthService);
  private url = 'http://localhost:8888/ebank-bot/chat/stream';
  readonly conversationId = crypto.randomUUID();

  stream(question: string): Observable<string> {
    return new Observable<string>((subscriber) => {
      const controller = new AbortController();
      const params = new URLSearchParams({ question, conversationId: this.conversationId });

      (async () => {
        try {
          const response = await fetch(`${this.url}?${params}`, {
            signal: controller.signal, headers: { Authorization: await this.auth.authorization() }
          });
          if (!response.ok) {
            throw new Error(`HTTP ${response.status}${response.statusText ? ` ${response.statusText}` : ''}`);
          }
          if (!response.body) throw new Error('La réponse du chatbot ne contient pas de flux.');
          const reader = response.body.getReader();
          const decoder = new TextDecoder();
          let buffer = '';

          const emitEvent = (event: string) => {
            const data = event
              .split(/\r?\n/)
              .filter((line) => line.startsWith('data:'))
              .map((line) => line.slice(5).trimStart())
              .join('\n');
            if (!data) return;

            const payload: unknown = JSON.parse(data);
            if (
              typeof payload === 'object' &&
              payload !== null &&
              't' in payload &&
              typeof payload.t === 'string'
            ) {
              subscriber.next(payload.t);
            } else {
              throw new Error('Format de réponse du chatbot inattendu.');
            }
          };

          while (true) {
            const { done, value } = await reader.read();
            if (done) {
              buffer += decoder.decode();
              if (buffer.trim()) emitEvent(buffer);
              break;
            }
            buffer += decoder.decode(value, { stream: true });
            const events = buffer.split(/\r?\n\r?\n/);
            buffer = events.pop() ?? '';
            for (const event of events) emitEvent(event);
          }
          subscriber.complete();
        } catch (e) {
          if (!controller.signal.aborted) subscriber.error(e);
        }
      })();

      return () => controller.abort();
    });
  }
}

import { Component, signal, inject } from '@angular/core';
import { AuthService } from './services/auth.service';
import { Credits } from './components/credits/credits';
import { Accounts } from './components/accounts/accounts';
import { Chat } from './components/chat/chat';
import { NewAccount } from './components/new-account/new-account';
import { Spinner } from './components/spinner/spinner';

@Component({
  selector: 'app-root',
  imports: [Accounts, Chat, NewAccount, Spinner, Credits],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  readonly auth = inject(AuthService);
  tab = signal<'accounts' | 'new' | 'chat' | 'credits'>('credits');
  constructor() { void this.auth.init().catch(() => this.auth.ready.set(true)); }
}

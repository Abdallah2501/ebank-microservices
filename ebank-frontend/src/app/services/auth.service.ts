import { Injectable, signal } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private realm = 'http://localhost:8180/realms/ebank/protocol/openid-connect';
  private client = 'ebank-angular';
  readonly roles = signal<string[]>([]);
  private token = '';
  private refresh = '';
  private expires = 0;
  private refreshing?: Promise<void>;
  readonly ready = signal(false);

  private encode(bytes: Uint8Array): string {
    return btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  }
  async init(): Promise<void> {
    const params = new URLSearchParams(location.search);
    if (params.has('code')) {
      const verifier = sessionStorage.getItem('ebank-verifier');
      const state = sessionStorage.getItem('ebank-state');
      if (!verifier || !state || params.get('state') !== state) throw new Error('Connexion invalide');
      sessionStorage.removeItem('ebank-verifier');
      sessionStorage.removeItem('ebank-state');
      await this.exchange({ grant_type: 'authorization_code', code: params.get('code')!, code_verifier: verifier,
        redirect_uri: location.origin + '/' });
      history.replaceState({}, '', '/');
    }
    this.ready.set(true);
  }
  async login(): Promise<void> {
    const verifier = this.encode(crypto.getRandomValues(new Uint8Array(32)));
    const state = this.encode(crypto.getRandomValues(new Uint8Array(24)));
    const challenge = this.encode(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))));
    sessionStorage.setItem('ebank-verifier', verifier);
    sessionStorage.setItem('ebank-state', state);
    const params = new URLSearchParams({ client_id: this.client, redirect_uri: location.origin + '/',
      response_type: 'code', scope: 'openid profile', state, code_challenge: challenge, code_challenge_method: 'S256' });
    location.href = this.realm + '/auth?' + params;
  }
  private async exchange(data: Record<string,string>): Promise<void> {
    const response = await fetch(this.realm + '/token', { method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({ client_id: this.client, ...data }) });
    if (!response.ok) throw new Error('Connexion expirée. Reconnecte-toi.');
    const result = await response.json();
    this.token = result.access_token;
    this.refresh = result.refresh_token;
    this.expires = Date.now() + result.expires_in * 1000;
    const claims = JSON.parse(atob(this.token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    this.roles.set(claims.realm_access?.roles ?? []);
  }
  async authorization(): Promise<string> {
    if (!this.token) throw new Error('Connecte-toi d’abord.');
    if (Date.now() > this.expires - 30000) {
      this.refreshing ??= this.exchange({ grant_type: 'refresh_token', refresh_token: this.refresh })
        .finally(() => this.refreshing = undefined);
      await this.refreshing;
    }
    return 'Bearer ' + this.token;
  }
  logout(): void {
    this.token = ''; this.refresh = ''; this.roles.set([]);
    location.href = this.realm + '/logout?' + new URLSearchParams({ client_id: this.client, post_logout_redirect_uri: location.origin + '/' });
  }
  has(role: string): boolean { return this.roles().includes(role); }
}

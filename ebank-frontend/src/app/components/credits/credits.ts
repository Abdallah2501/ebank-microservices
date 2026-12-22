import { Component, inject, signal, OnDestroy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DecimalPipe, KeyValuePipe } from '@angular/common';
import { AuthService } from '../../services/auth.service';
import { Credit, CreditService } from '../../services/credit.service';
import { BankAccountService } from '../../services/bank-account.service';
import { BankAccount } from '../../models/bank-account.model';
import { Subscription, interval } from 'rxjs';
@Component({
  selector:'app-credits', imports:[FormsModule,DecimalPipe,KeyValuePipe], templateUrl:'./credits.html'
})
export class Credits implements OnDestroy {
  readonly auth=inject(AuthService);
  private api=inject(CreditService);
  private accountsApi=inject(BankAccountService);
  accounts=signal<BankAccount[]>([]);
  accountId=''; operationType='CREDIT'; operationAmount=100;
  rows=signal<Credit[]>([]);
  dashboard=signal<{pending:number;accepted:number;refused:number;averageSeconds:number}|null>(null);
  stats=signal<Record<string,{count:number;debits:number;credits:number}>>({});
  message=signal('');
  amount=10000; months=12; from=''; to='';
  reasons:Record<string,string>={};
  private timer?:Subscription;
  constructor() {
    this.load();
    if(this.auth.has('conseiller')) this.accountsApi.getAccounts().subscribe({
      next: a=>this.accounts.set(a), error:this.error});
    this.timer=interval(5000).subscribe(()=>this.auth.has('conseiller')?this.refreshDashboard():this.load());
  }
  ngOnDestroy() { this.timer?.unsubscribe(); }
  accountLabel(account: BankAccount): string {
    const name = account.customer?.name;
    const client = name && name !== 'Not Available' ? name : 'Client indisponible';
    const type = account.type === 'CURRENT_ACCOUNT' ? 'Courant' : 'Épargne';
    return `${client} · ${type} · ${account.balance.toLocaleString('fr-FR', {maximumFractionDigits: 2})} ${account.currency} · …${account.accountId.slice(-6)}`;
  }
  private error=()=>this.message.set('Une erreur est survenue. Vérifie ta connexion et les données.');
  load() {
    (this.auth.has('conseiller')?this.api.all():this.api.mine()).subscribe({next:r=>this.rows.set(r),error:this.error});
    if(this.auth.has('conseiller')) this.refreshDashboard();
  }
  refreshDashboard() {
    this.api.dashboard(this.from,this.to).subscribe({next:r=>this.dashboard.set(r),error:this.error});
    this.api.stats().subscribe({next:r=>this.stats.set(r),error:this.error});
    this.api.all().subscribe({next:r=>this.rows.set(r),error:this.error});
  }
  submit() {
    if(!confirm('Confirmer le dépôt de cette demande ?')) return;
    this.api.create(this.amount,this.months).subscribe({
      next:r=>{this.message.set('Demande déposée · '+r.reference);this.load();},error:this.error});
  }
  link() {
    this.api.link().subscribe({next:r=>this.message.set('Envoie en privé au bot Telegram /lier '+r.code+' dans les 5 minutes.'),error:this.error});
  }
  linkAdvisor() {
    this.api.advisorLink().subscribe({next:r=>this.message.set('Envoie en privé au bot Telegram /conseiller '+r.code+' dans les 5 minutes. Accès valable 1 heure.'),error:this.error});
  }
  linkDiscordAdvisor() {
    this.api.advisorLink().subscribe({next:r=>this.message.set('Envoie en message privé au bot Discord /conseiller '+r.code+' dans les 5 minutes. Accès valable 1 heure.'),error:this.error});
  }
  decide(ref:string,status:string) {
    const reason=this.reasons[ref]?.trim();
    if (!reason) return;
    this.api.decide(ref,status,reason).subscribe({
      next:()=>{this.message.set('Décision enregistrée.');delete this.reasons[ref];this.load();},error:this.error});
  }
  recordOperation() {
    this.api.operation(this.accountId,this.operationType,this.operationAmount).subscribe({
      next:()=>{this.message.set('Opération enregistrée.');this.refreshDashboard();},error:this.error});
  }
}

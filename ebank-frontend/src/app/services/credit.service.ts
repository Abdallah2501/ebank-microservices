import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
export interface Credit {
  reference:string; amount:number; months:number; channel:string; status:string; reason?:string;
  customerName?:string;
}
@Injectable({providedIn:'root'})
export class CreditService {
  private http=inject(HttpClient);
  private url='http://localhost:8888/credit-service/api/credits';
  mine() { return this.http.get<Credit[]>(this.url+'/mine'); }
  all() { return this.http.get<Credit[]>(this.url); }
  create(amount:number,months:number) { return this.http.post<Credit>(this.url,{amount,months}); }
  link() { return this.http.post<{code:string}>(this.url+'/telegram-link',{}); }
  advisorLink() { return this.http.post<{code:string}>(this.url+'/telegram-advisor-link',{}); }
  decide(ref:string,status:string,reason:string) { return this.http.patch<Credit>(this.url+'/'+encodeURIComponent(ref),{status,reason}); }
  dashboard(from:string,to:string) {
    return this.http.get<{pending:number;accepted:number;refused:number;averageSeconds:number}>(this.url+'/dashboard',
      {params:{...(from?{from}:{}),...(to?{to}:{})}});
  }
  stats() { return this.http.get<Record<string,{count:number;debits:number;credits:number}>>(
    'http://localhost:8888/analytics-service/api/stats'); }
  operation(accountId:string,type:string,amount:number) {
    return this.http.post('http://localhost:8888/ebank-service/api/operations',{accountId,type,amount});
  }
}

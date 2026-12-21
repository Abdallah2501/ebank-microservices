import { inject } from '@angular/core';
import { HttpInterceptorFn } from '@angular/common/http';
import { from, switchMap } from 'rxjs';
import { AuthService } from '../services/auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith('http://localhost:8888/')) return next(request);
  const auth = inject(AuthService);
  return from(auth.authorization()).pipe(switchMap(token =>
    next(request.clone({ setHeaders: { Authorization: token } }))));
};

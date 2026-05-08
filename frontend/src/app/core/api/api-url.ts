import { environment } from '../../../environments/environment';

export const apiUrl = (path: string): string => {
  if (!path.startsWith('/')) {
    path = '/' + path;
  }
  return `${environment.apiBaseUrl}${path}`;
};

import { ApplicationConfig } from '@angular/core';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { routes } from './app.routes';
import { UPLOAD_API_BASE_URL } from './upload-api.token';
import { environment } from 'src/environment/environment';

export const appConfig: ApplicationConfig = {
  providers: [
    provideRouter(routes), 
    provideHttpClient(), 
    {
      provide:UPLOAD_API_BASE_URL, 
      useValue: environment.apiBaseUrl
    }
  ]
};

import { HttpErrorResponse } from '@angular/common/http';

export interface ApiErrorResponse {
  status?: number;
  message?: string;
  error?: string; // Pour les messages d'erreur simples du backend
  errors?: Record<string, string>; // Pour les erreurs de validation de champ
  timestamp?: string;
}

export const extractApiErrorMessage = (error: unknown, fallback = 'Une erreur est survenue.'): string => {
  // Log complet pour débogage
  console.log('=== FULL ERROR OBJECT ===');
  console.log(JSON.stringify(error, null, 2));
  console.log('========================');

  if (!error) {
    return fallback;
  }

  const httpError = error as HttpErrorResponse;
  const errorBody = httpError.error as ApiErrorResponse | string;

  // 1. Gérer les messages spécifiques basés sur le statut HTTP
  switch (httpError.status) {
    case 403:
      return 'Vous n\'avez pas le droit d\'effectuer cette action.';
    case 404:
      return 'La ressource demandée n\'existe plus.';
    case 409:
      return 'Impossible d\'effectuer cette action en raison de conflits de données.';
    case 500:
      return 'Une erreur serveur inattendue est survenue.';
  }

  // 2. Tenter d'extraire un message du corps de l'erreur (JSON ou texte brut)
  if (typeof errorBody === 'object' && errorBody !== null) {
    // Priorité aux erreurs de champ
    if (errorBody.errors && typeof errorBody.errors === 'object') {
      const firstFieldMessage = Object.values(errorBody.errors)[0];
      if (firstFieldMessage) {
        console.log('Found in error.error.errors:', firstFieldMessage);
        return firstFieldMessage as string;
      }
    }

    // Ensuite le message principal du backend
    if (errorBody.message) {
      console.log('Found in error.error.message:', errorBody.message);
      return errorBody.message;
    }

    // Ensuite un message d'erreur simple (souvent pour les BusinessException)
    if (errorBody.error) {
      console.log('Found in error.error:', errorBody.error);
      return errorBody.error;
    }
  }

  // 3. Message de l'objet HttpErrorResponse lui-même
  if (httpError.message) {
    console.log('Found in httpError.message:', httpError.message);
    return httpError.message;
  }

  // 4. Fallback si rien n'est trouvé
  return fallback;
};

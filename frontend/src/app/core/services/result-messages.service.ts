import { Injectable, signal } from '@angular/core';

export type ResultMessageKind = 'error' | 'success';

interface ResultMessage {
  id: symbol;
  kind: ResultMessageKind;
  text: string;
}

@Injectable({ providedIn: 'root' })
export class ResultMessagesService {
  private readonly visibleMessages = signal<readonly ResultMessage[]>([]);
  readonly messages = this.visibleMessages.asReadonly();

  show(id: symbol, kind: ResultMessageKind, text: string): void {
    this.visibleMessages.update((messages) => [
      { id, kind, text },
      ...messages.filter((message) => message.id !== id),
    ]);
  }

  dismiss(id: symbol): void {
    this.visibleMessages.update((messages) =>
      messages.some((message) => message.id === id)
        ? messages.filter((message) => message.id !== id)
        : messages,
    );
  }
}

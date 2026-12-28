import { DestroyRef, Directive, effect, inject, input } from '@angular/core';

import { ResultMessagesService, type ResultMessageKind } from '../../core/services/result-messages.service';

@Directive({ selector: '[appResultMessage]' })
export class ResultMessageDirective {
  readonly text = input.required<string>({ alias: 'appResultMessage' });
  readonly resultKind = input<ResultMessageKind>('error');

  private readonly messages = inject(ResultMessagesService);
  private readonly id = Symbol();

  constructor() {
    effect(() => {
      const text = String(this.text() ?? '').trim();
      const kind = this.resultKind();
      if (text) {
        this.messages.show(this.id, kind, text);
      } else {
        this.messages.dismiss(this.id);
      }
    });

    inject(DestroyRef).onDestroy(() => this.messages.dismiss(this.id));
  }
}

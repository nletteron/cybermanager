import { Component, computed, inject } from '@angular/core';

import { ResultMessagesService } from '../../../core/services/result-messages.service';

@Component({
  selector: 'app-result-messages',
  template: `
    @for (group of groups; track group.role) {
      <div [attr.role]="group.role" aria-atomic="false">
        @for (message of group.messages(); track message.id) {
          <div class="result" [class.result-error]="message.kind === 'error'">
            <p>{{ message.text }}</p>
            <button type="button" class="result-close" aria-label="Fermer le message"
                    (click)="results.dismiss(message.id)">×</button>
          </div>
        }
      </div>
    }
  `,
  styleUrl: './result-messages.component.css',
})
export class ResultMessagesComponent {
  protected readonly results = inject(ResultMessagesService);
  protected readonly groups = [
    { role: 'alert', messages: computed(() => this.results.messages().filter(({ kind }) => kind === 'error')) },
    { role: 'status', messages: computed(() => this.results.messages().filter(({ kind }) => kind === 'success')) },
  ];
}

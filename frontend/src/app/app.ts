import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { ResultMessagesComponent } from './shared/components/result-messages/result-messages.component';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, ResultMessagesComponent],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {}

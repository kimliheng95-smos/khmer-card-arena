import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';

import { CREATOR_PROFILE } from '../../shared/data/creator-profile';

@Component({
  selector: 'app-contact',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './contact.html',
})
export class Contact {
  readonly creator = CREATOR_PROFILE;
}

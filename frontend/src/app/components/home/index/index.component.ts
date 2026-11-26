import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '../../../services/auth.service';

@Component({
  selector: 'app-index',
  standalone: false,
  templateUrl: './index.component.html',
  styleUrl: './index.component.scss',
})
export class IndexComponent {
  username = inject(AuthService).getUsername();

  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);

  goToLobby(): void {
    this.router.navigate(['/game/lobby']);
  }

  logout(): void {
    this.authService.logout();
  }
}

import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { EMPTY } from 'rxjs';

import { PokDengTable } from './pokdeng-table';
import { GameService } from '../../../core/services/game';

describe('PokDengTable', () => {
  let component: PokDengTable;
  let fixture: ComponentFixture<PokDengTable>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PokDengTable],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: GameService,
          useValue: {
            connect: () => () => {},
            getState: () => EMPTY,
            pokDengHit: () => EMPTY,
            pokDengStand: () => EMPTY,
            dealNow: () => EMPTY,
            stopGame: () => EMPTY,
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PokDengTable);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('allows acting when seated and not yet stood', () => {
    component.myUserId.set(7);
    component.state.set({
      roomId: 1,
      gameType: 'POK_DENG',
      phase: 'ACTION',
      roundNumber: 1,
      phaseEndsAt: Date.now() + 15_000,
      serverTime: Date.now(),
      ante: 100,
      pot: 200,
      seats: [
        {
          userId: 7,
          username: 'alice',
          displayName: 'Alice',
          bot: false,
          chips: 1000,
          cardCount: 2,
          hand: [
            { rank: '2', suit: 'SPADES', value: 2 },
            { rank: '3', suit: 'HEARTS', value: 3 },
          ],
          points: 5,
          handLabel: '5 Points',
          stood: false,
          winner: false,
          lastNet: 0,
        },
      ],
      message: 'Hit or Stand!',
    });

    expect(component.canAct()).toBe(true);
    expect(component.cardBacks(2).length).toBe(2);
  });
});

import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { EMPTY } from 'rxjs';

import { TienLenTable } from './tienlen-table';
import { GameService, TienLenState } from '../../../core/services/game';

function makeState(overrides: Partial<TienLenState> = {}): TienLenState {
  return {
    roomId: 3,
    gameType: 'TIEN_LEN',
    phase: 'PLAYING',
    roundNumber: 1,
    phaseEndsAt: Date.now() + 20_000,
    serverTime: Date.now(),
    currentTurnIndex: 0,
    lastPlayedSeatIndex: -1,
    lastComboType: null,
    tableCards: [],
    winnerName: null,
    pot: 200,
    seats: [
      {
        userId: 7,
        username: 'alice',
        displayName: 'Alice',
        bot: false,
        chips: 1000,
        cardCount: 13,
        hand: [{ rank: '3', suit: 'SPADES', value: 3 }],
        passed: false,
        lastNet: 0,
      },
      {
        userId: 8,
        username: 'bob',
        displayName: 'Bob',
        bot: false,
        chips: 1000,
        cardCount: 13,
        hand: null,
        passed: false,
        lastNet: 0,
      },
    ],
    message: "Alice's turn",
    ...overrides,
  };
}

describe('TienLenTable', () => {
  let component: TienLenTable;
  let fixture: ComponentFixture<TienLenTable>;
  let playSpy: ReturnType<typeof vi.fn>;

  beforeEach(async () => {
    playSpy = vi.fn(() => EMPTY);
    await TestBed.configureTestingModule({
      imports: [TienLenTable],
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: GameService,
          useValue: {
            connect: () => () => {},
            getState: () => EMPTY,
            tienLenPlay: playSpy,
            tienLenPass: () => EMPTY,
            stopGame: () => EMPTY,
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TienLenTable);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('selects and plays cards on the player turn', () => {
    component.roomId = 3;
    component.myUserId.set(7);
    const card = { rank: '3', suit: 'SPADES' as const, value: 3 };
    component.state.set(makeState());

    expect(component.isMyTurn()).toBe(true);
    component.toggleCard(card);
    expect(component.isSelected(card)).toBe(true);
    component.playSelected();
    expect(playSpy).toHaveBeenCalledWith(3, [{ rank: '3', suit: 'SPADES' }]);
  });

  it('keeps previously played cards visible and only evicts oldest plays when table capacity fills', () => {
    component.myUserId.set(7);
    component.applyState(makeState({ roundNumber: 1, tableCards: [] }));
    expect(component.isDealingCards()).toBe(true);

    component.applyState(
      makeState({
        roundNumber: 1,
        lastPlayedSeatIndex: 0,
        lastComboType: 'SINGLE',
        tableCards: [{ rank: '3', suit: 'SPADES', value: 3 }],
      }),
    );
    component.applyState(
      makeState({
        roundNumber: 1,
        lastPlayedSeatIndex: 1,
        lastComboType: 'SINGLE',
        tableCards: [{ rank: '7', suit: 'HEARTS', value: 7 }],
      }),
    );
    expect(component.previousPlays().length).toBe(1);
    expect(component.previousPlays()[0].cards[0].rank).toBe('3');
    expect(component.latestPlay()?.cards[0].rank).toBe('7');

    // Fill past 16 cards with 6-card straights so older entries trim cleanly
    const straightA = ['3', '4', '5', '6', '7', '8'].map((r, idx) => ({
      rank: r,
      suit: 'CLUBS' as const,
      value: 3 + idx,
    }));
    const straightB = ['5', '6', '7', '8', '9', '10'].map((r, idx) => ({
      rank: r,
      suit: 'DIAMONDS' as const,
      value: 5 + idx,
    }));
    const straightC = ['7', '8', '9', '10', 'J', 'Q'].map((r, idx) => ({
      rank: r,
      suit: 'HEARTS' as const,
      value: 7 + idx,
    }));

    component.applyState(
      makeState({ lastPlayedSeatIndex: 0, lastComboType: 'STRAIGHT', tableCards: straightA }),
    );
    component.applyState(
      makeState({ lastPlayedSeatIndex: 1, lastComboType: 'STRAIGHT', tableCards: straightB }),
    );
    component.applyState(
      makeState({ lastPlayedSeatIndex: 0, lastComboType: 'STRAIGHT', tableCards: straightC }),
    );

    const totalCardsShown = component.playedPile().reduce((sum, p) => sum + p.cards.length, 0);
    expect(totalCardsShown).toBeLessThanOrEqual(16);
    expect(component.latestPlay()?.cards[0].rank).toBe('7');
    expect(component.latestPlay()?.cards.length).toBe(6);

    // Free lead clears the trick pile
    component.applyState(makeState({ roundNumber: 1, tableCards: [] }));
    expect(component.playedPile().length).toBe(0);
  });
});

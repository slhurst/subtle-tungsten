package org.merrihurst.subtletungsten.service;

import org.merrihurst.career.Beginnings;
import org.merrihurst.career.CareerEngine;
import org.merrihurst.career.IncomeSource;
import org.merrihurst.career.SquadDesk;
import org.merrihurst.career.UserMarket;
import org.merrihurst.career.choices.ComputerChoices;
import org.merrihurst.career.choices.UserClubChoices;
import org.merrihurst.career.event.EventPlayer;
import org.merrihurst.career.sport.Sport;
import org.merrihurst.career.squad.LineUp;
import org.merrihurst.career.world.AthleteGenerator;
import org.merrihurst.career.world.ClubDirectory;
import org.merrihurst.career.world.GroundGenerator;
import org.merrihurst.career.world.PlayerGenerator;
import org.merrihurst.career.world.WorldGenerator;
import org.merrihurst.career.world.YoungPlayers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The career's core as the app wires it. The core knows nothing of Spring, so that another sport, or a library user,
 * can build it by hand; the app makes its objects beans here, from the sport and the static clubs it has.
 */
@Configuration
public class CareerBeans {

    @Bean
    public PlayerGenerator playerGenerator(AthleteGenerator athletes) {
        return new PlayerGenerator(athletes);
    }

    @Bean
    public YoungPlayers youngPlayers(PlayerGenerator players) {
        return new YoungPlayers(players);
    }

    @Bean
    public WorldGenerator worldGenerator(PlayerGenerator players, GroundGenerator grounds) {
        return new WorldGenerator(players, grounds);
    }

    @Bean
    public ComputerChoices computerChoices(ClubDirectory clubs, LineUp lineUp) {
        return new ComputerChoices(clubs, lineUp);
    }

    @Bean
    public UserClubChoices userClubChoices(ComputerChoices computer) {
        return new UserClubChoices(computer);
    }

    @Bean
    public UserMarket userMarket(ClubDirectory clubs, Sport sport) {
        return new UserMarket(clubs, sport);
    }

    @Bean
    public SquadDesk squadDesk(ClubDirectory clubs) {
        return new SquadDesk(clubs);
    }

    @Bean
    public CareerEngine careerEngine(ClubDirectory clubs, YoungPlayers players, Sport sport, WorldGenerator worlds,
                                     EventPlayer events, IncomeSource income, Beginnings beginnings,
                                     ComputerChoices computer, UserClubChoices user) {
        return new CareerEngine(clubs, players, sport, worlds, events, income, beginnings, computer, user);
    }
}
